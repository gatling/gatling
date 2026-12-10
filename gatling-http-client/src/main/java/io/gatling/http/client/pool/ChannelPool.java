/*
 * Copyright 2011-2026 GatlingCorp (https://gatling.io)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *  http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.gatling.http.client.pool;

import static io.gatling.http.client.util.Assertions.assertNotNull;

import io.netty.channel.Channel;
import io.netty.handler.codec.http2.Http2Connection;
import io.netty.util.Attribute;
import io.netty.util.AttributeKey;
import io.netty.util.collection.LongObjectHashMap;
import io.netty.util.collection.LongObjectMap;
import java.net.InetSocketAddress;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ChannelPool {

  private static final Logger LOGGER = LoggerFactory.getLogger(ChannelPool.class);

  // what the pool knows about a channel: a single attribute, as the pool is on the hot path of
  // every
  // request and attributes lookups aren't free. Only accessed from the channel's event loop.
  private static final class ChannelState {
    private ChannelPoolKey key;
    private long touchNanos;
    // null for HTTP/1 channels
    private Http2Connection http2Connection;
    private boolean http2Pooled;
    private boolean goAway;
  }

  private static final AttributeKey<ChannelState> CHANNEL_STATE = AttributeKey.valueOf("poolState");

  static final int INITIAL_CLIENT_MAP_SIZE = 1000;
  static final int INITIAL_KEY_PER_CLIENT_MAP_SIZE = 2;
  static final int INITIAL_CHANNEL_QUEUE_SIZE = 2;

  // keyed with the primitive clientId, so looking up a client's channels doesn't box it
  private final LongObjectMap<Map<RemoteKey, Queue<Channel>>> channels =
      new LongObjectHashMap<>(INITIAL_CLIENT_MAP_SIZE);
  private final CoalescingChannelPool coalescingChannelPool = new CoalescingChannelPool();

  private Queue<Channel> remoteChannels(ChannelPoolKey key) {
    Map<RemoteKey, Queue<Channel>> clientChannels = channels.get(key.clientId);
    if (clientChannels == null) {
      clientChannels = new HashMap<>(INITIAL_KEY_PER_CLIENT_MAP_SIZE);
      channels.put(key.clientId, clientChannels);
    }
    return clientChannels.computeIfAbsent(
        key.remoteKey, k -> new ArrayDeque<>(INITIAL_CHANNEL_QUEUE_SIZE));
  }

  private static ChannelState state(Channel channel) {
    return channel.attr(CHANNEL_STATE).get();
  }

  private static ChannelState stateOrCreate(Channel channel) {
    Attribute<ChannelState> attribute = channel.attr(CHANNEL_STATE);
    ChannelState state = attribute.get();
    if (state == null) {
      state = new ChannelState();
      attribute.set(state);
    }
    return state;
  }

  // a channel is either HTTP/1 or has its Http2Connection registered when its handlers are
  // installed, before it can be used or offered
  public static boolean isHttp2(Channel channel) {
    ChannelState state = state(channel);
    return state != null && state.http2Connection != null;
  }

  public static void registerPoolKey(Channel channel, ChannelPoolKey key) {
    stateOrCreate(channel).key = key;
  }

  public static void registerHttp2Connection(Channel channel, Http2Connection http2Connection) {
    stateOrCreate(channel).http2Connection = http2Connection;
  }

  public static void markAsGoAway(Channel channel) {
    stateOrCreate(channel).goAway = true;
  }

  private static boolean canOpenStream(ChannelState state) {
    return !state.goAway && state.http2Connection.local().canOpenStream();
  }

  public Channel poll(ChannelPoolKey key) {
    Queue<Channel> channels = remoteChannels(key);

    Iterator<Channel> it = channels.iterator();

    while (it.hasNext()) {
      Channel channel = it.next();

      if (!channel.isActive()) {
        it.remove();
      } else {
        ChannelState state = state(channel);
        if (state.http2Connection == null) {
          it.remove();
          LOGGER.debug("Retrieved HTTP/1 channel from pool for key {}", key);
          return channel;
        } else if (canOpenStream(state)) {
          LOGGER.debug("Retrieved HTTP/2 channel from pool for key {}", key);
          state.touchNanos = System.nanoTime();
          return channel;
        }
      }
    }

    LOGGER.debug("No channel in the pool for key {}", key);
    return null;
  }

  public Channel pollCoalescedChannel(
      long clientId, String domain, List<InetSocketAddress> addresses) {
    Channel channel =
        coalescingChannelPool.getCoalescedChannel(
            clientId, domain, addresses, chan -> canOpenStream(state(chan)));
    if (channel != null) {
      LOGGER.debug("Retrieved channel from coalescing pool for domain {}", domain);
    }
    return channel;
  }

  public void offerCoalescedChannel(
      Set<String> subjectAlternativeNames,
      InetSocketAddress address,
      Channel channel,
      ChannelPoolKey key) {
    IpAndPort ipAndPort = new IpAndPort(address.getAddress().getAddress(), address.getPort());
    LOGGER.debug(
        "Offering channel entry {} with subjectAlternativeNames {} to coalescing pool",
        ipAndPort,
        subjectAlternativeNames);
    coalescingChannelPool.addEntry(key.clientId, ipAndPort, subjectAlternativeNames, channel);
  }

  public void offer(Channel channel) {
    ChannelState state = state(channel);
    ChannelPoolKey key = state != null ? state.key : null;
    assertNotNull(key, "Channel doesn't have a key");
    state.touchNanos = System.nanoTime();

    LOGGER.debug("Offering channel entry {} to pool", key);

    if (state.http2Connection == null) {
      remoteChannels(key).offer(channel);
    } else if (!state.http2Pooled) {
      state.http2Pooled = true;
      // we never remove from the queue, so we only offer the first time
      remoteChannels(key).offer(channel);
    }
  }

  public void closeIdleChannels(long idleTimeoutNanos) {
    long now = System.nanoTime();
    for (LongObjectMap.PrimitiveEntry<Map<RemoteKey, Queue<Channel>>> clientEntry :
        channels.entries()) {
      for (Queue<Channel> remoteChannels : clientEntry.value().values()) {
        // remove through the iterator: removing from the deque while iterating over it can throw a
        // ConcurrentModificationException
        for (Iterator<Channel> it = remoteChannels.iterator(); it.hasNext(); ) {
          Channel channel = it.next();
          ChannelState state = state(channel);
          boolean http2 = state.http2Connection != null;
          if (now - state.touchNanos > idleTimeoutNanos
              && (!http2 || state.http2Connection.numActiveStreams() == 0)) {
            channel.close();
            it.remove();
            if (http2) {
              coalescingChannelPool.deleteIdleEntry(clientEntry.key(), channel);
            }
          }
        }
      }
    }
  }

  public void flushClientIdChannelPoolPartitions(long clientId) {
    Map<RemoteKey, Queue<Channel>> clientChannel = channels.remove(clientId);
    if (clientChannel != null) {
      for (Queue<Channel> remoteChannels : clientChannel.values()) {
        for (Channel channel : remoteChannels) {
          channel.close();
        }
      }
      coalescingChannelPool.deleteClientEntries(clientId);
    }
  }

  @Override
  public String toString() {
    return "ChannelPool{"
        + "channels="
        + channels
        + ", coalescingChannelPool="
        + coalescingChannelPool
        + '}';
  }
}
