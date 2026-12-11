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

package io.gatling.javaapi.core;

import static io.gatling.javaapi.core.internal.Converters.*;
import static io.gatling.javaapi.core.internal.Expressions.*;

import io.gatling.commons.stats.assertion.AssertionPath;
import io.gatling.javaapi.core.condition.*;
import io.gatling.javaapi.core.error.Errors;
import io.gatling.javaapi.core.exec.Execs;
import io.gatling.javaapi.core.exec.Executable;
import io.gatling.javaapi.core.feed.Feeds;
import io.gatling.javaapi.core.group.Groups;
import io.gatling.javaapi.core.internal.*;
import io.gatling.javaapi.core.loop.*;
import io.gatling.javaapi.core.pause.Paces;
import io.gatling.javaapi.core.pause.Pauses;
import io.gatling.javaapi.core.pause.RendezVous;
import io.pebbletemplates.pebble.extension.Extension;
import java.io.InputStream;
import java.time.Duration;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import scala.collection.immutable.Seq;

/** The entrypoint of the Gatling core DSL */
public final class CoreDsl {

  private CoreDsl() {}

  public static final DeploymentInfo deploymentInfo = DeploymentInfo.INSTANCE;

  ////////// CoreDsl

  /**
   * Create a new immutable Scenario builder
   *
   * @param name the scenario name
   * @return a new Scenario builder
   */
  public static @NonNull ScenarioBuilder scenario(@NonNull String name) {
    return new ScenarioBuilder(name);
  }

  /**
   * Create a new AllowList based on some <a
   * href="https://docs.oracle.com/javase/8/docs/api/java/util/regex/Pattern.html">Java regular
   * expression patterns</a>. Typically used to filter HTTP resources.
   *
   * @param patterns some Java regex patterns
   * @return a new AllowList
   */
  public static Filter.@NonNull AllowList AllowList(@NonNull String... patterns) {
    return AllowList(Arrays.asList(patterns));
  }

  /**
   * Create a new AllowList based on some <a
   * href="https://docs.oracle.com/javase/8/docs/api/java/util/regex/Pattern.html">Java regular
   * expression patterns</a> Typically used to filter HTTP resources.
   *
   * @param patterns some Java regex patterns
   * @return a new AllowList
   */
  public static Filter.@NonNull AllowList AllowList(@NonNull List<String> patterns) {
    return new Filter.AllowList(patterns);
  }

  /**
   * Create a new DenyList based on some <a
   * href="https://docs.oracle.com/javase/8/docs/api/java/util/regex/Pattern.html">Java regular
   * expression patterns</a> Typically used to filter HTTP resources.
   *
   * @param patterns some Java regex patterns
   * @return a new DenyList
   */
  public static Filter.@NonNull DenyList DenyList(@NonNull String... patterns) {
    return DenyList(Arrays.asList(patterns));
  }

  /**
   * Create a new DenyList based on some <a
   * href="https://docs.oracle.com/javase/8/docs/api/java/util/regex/Pattern.html">Java regular
   * expression patterns</a> Typically used to filter HTTP resources.
   *
   * @param patterns some Java regex patterns
   * @return a new DenyList
   */
  public static Filter.@NonNull DenyList DenyList(@NonNull List<String> patterns) {
    return new Filter.DenyList(patterns);
  }

  ////////// StructureBuilder.Execs
  /**
   * Bootstrap a new ChainBuilder from a function that manipulates the {@link Session}, see {@link
   * Execs#exec(Function)}.
   *
   * @param f the function
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder exec(@NonNull Function<Session, Session> f) {
    return ChainBuilder.EMPTY.exec(f);
  }

  /**
   * Bootstrap a new {@link ChainBuilder} from some {@link ChainBuilder}s, see {@link
   * Execs#exec(Executable, Executable[])}.
   *
   * @param executable some {@link ChainBuilder} or {@link ActionBuilder}
   * @param executables other {@link ChainBuilder}s or {@link ActionBuilder}s
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder exec(
      @NonNull Executable executable, @NonNull Executable... executables) {
    return exec(Executables.toChainBuilders(executable, executables));
  }

  /**
   * Bootstrap a new {@link ChainBuilder} from some {@link ChainBuilder}s, see {@link
   * Execs#exec(List)}.
   *
   * @param chainBuilders some {@link ChainBuilder}s
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder exec(@NonNull List<ChainBuilder> chainBuilders) {
    return ChainBuilder.EMPTY.exec(chainBuilders);
  }

  /**
   * Bootstrap a new {@link ChainBuilder} that stores the result of a Gatling Expression Language
   * String in the Session, see {@link Execs#setInSession(String, String)}.
   *
   * @param input the value to store, expressed as a Gatling Expression Language String
   * @param attributeName the name of the attribute to store the value into
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder setInSession(
      @NonNull String input, @NonNull String attributeName) {
    return ChainBuilder.EMPTY.setInSession(input, attributeName);
  }

  /**
   * Bootstrap a new {@link ChainBuilder} that stores the result of a function in the Session, see
   * {@link Execs#setInSession(Function, String)}.
   *
   * @param input the value to store, expressed as a function
   * @param attributeName the name of the attribute to store the value into
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder setInSession(
      @NonNull Function<Session, Object> input, @NonNull String attributeName) {
    return ChainBuilder.EMPTY.setInSession(input, attributeName);
  }

  ////////// StructureBuilder.Pauses
  /**
   * Bootstrap a new ChainBuilder with a pause, see {@link Pauses#pause(long)}.
   *
   * @param duration the pause duration in seconds
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(long duration) {
    return ChainBuilder.EMPTY.pause(duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a pause, see {@link Pauses#pause(long, PauseType)}.
   *
   * @param duration the pause duration in seconds
   * @param pauseType the type of pause
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(long duration, @NonNull PauseType pauseType) {
    return ChainBuilder.EMPTY.pause(duration, pauseType);
  }

  /**
   * Bootstrap a new ChainBuilder with a pause, see {@link Pauses#pause(Duration)}.
   *
   * @param duration the pause duration
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(@NonNull Duration duration) {
    return ChainBuilder.EMPTY.pause(duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a pause, see {@link Pauses#pause(Duration, PauseType)}.
   *
   * @param duration the pause duration
   * @param pauseType the type of pause
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(
      @NonNull Duration duration, @NonNull PauseType pauseType) {
    return ChainBuilder.EMPTY.pause(duration, pauseType);
  }

  /**
   * Bootstrap a new ChainBuilder with a pause as a Gatling Expression Language string, see {@link
   * Pauses#pause(String)}.
   *
   * @param duration the pause duration as a Gatling Expression Language string
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(@NonNull String duration) {
    return ChainBuilder.EMPTY.pause(duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a pause as a Gatling Expression Language string, see {@link
   * Pauses#pause(String, PauseType)}.
   *
   * @param duration the pause duration as a Gatling Expression Language string
   * @param pauseType the type of pause
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(
      @NonNull String duration, @NonNull PauseType pauseType) {
    return ChainBuilder.EMPTY.pause(duration, pauseType);
  }

  /**
   * Bootstrap a new ChainBuilder with a pause as a function, see {@link Pauses#pause(Function)}.
   *
   * @param f the pause duration as a function
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(@NonNull Function<Session, Duration> f) {
    return ChainBuilder.EMPTY.pause(f);
  }

  /**
   * Bootstrap a new ChainBuilder with a pause as a function, see {@link Pauses#pause(Function,
   * PauseType)}.
   *
   * @param f the pause duration as a function
   * @param pauseType the type of pause
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(
      @NonNull Function<Session, Duration> f, @NonNull PauseType pauseType) {
    return ChainBuilder.EMPTY.pause(f, pauseType);
  }

  /**
   * Bootstrap a new ChainBuilder with a pause computed randomly between 2 values in seconds, see
   * {@link Pauses#pause(long, long)}.
   *
   * @param min the pause minimum in seconds
   * @param max the pause maximum in seconds
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(long min, long max) {
    return ChainBuilder.EMPTY.pause(min, max);
  }

  /**
   * Bootstrap a new ChainBuilder with a pause computed randomly between 2 values in seconds, see
   * {@link Pauses#pause(long, long, PauseType)}.
   *
   * @param min the pause minimum in seconds
   * @param max the pause maximum in seconds
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(long min, long max, @NonNull PauseType pauseType) {
    return ChainBuilder.EMPTY.pause(min, max, pauseType);
  }

  /**
   * Bootstrap a new ChainBuilder with a pause computed randomly between 2 values, * see {@link
   * Pauses#pause(Duration, Duration)}.
   *
   * @param min the pause minimum
   * @param max the pause maximum
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(@NonNull Duration min, @NonNull Duration max) {
    return ChainBuilder.EMPTY.pause(min, max);
  }

  /**
   * Bootstrap a new ChainBuilder with a pause computed randomly between 2 values, see {@link
   * Pauses#pause(Duration, Duration, PauseType)}.
   *
   * @param min the pause minimum
   * @param max the pause maximum
   * @param pauseType the type of pause
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(
      @NonNull Duration min, @NonNull Duration max, @NonNull PauseType pauseType) {
    return ChainBuilder.EMPTY.pause(min, max, pauseType);
  }

  /**
   * Bootstrap a new ChainBuilder with a pause computed randomly between 2 values as a Gatling
   * Expression Language string, see {@link Pauses#pause(String, String)}.
   *
   * @param min the pause minimum
   * @param max the pause maximum
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(@NonNull String min, @NonNull String max) {
    return ChainBuilder.EMPTY.pause(min, max);
  }

  /**
   * Bootstrap a new ChainBuilder with a pause computed randomly between 2 values as a Gatling
   * Expression Language string, see {@link Pauses#pause(String, String, PauseType)}.
   *
   * @param min the pause minimum
   * @param max the pause maximum
   * @param pauseType the type of pause
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(
      @NonNull String min, @NonNull String max, @NonNull PauseType pauseType) {
    return ChainBuilder.EMPTY.pause(min, max, pauseType);
  }

  /**
   * Bootstrap a new ChainBuilder with a pause computed randomly between 2 values as functions, see
   * {@link Pauses#pause(Function, Function)}.
   *
   * @param min the pause minimum
   * @param max the pause maximum
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(
      @NonNull Function<Session, Duration> min, @NonNull Function<Session, Duration> max) {
    return ChainBuilder.EMPTY.pause(min, max);
  }

  /**
   * Bootstrap a new ChainBuilder with a pause computed randomly between 2 values as functions, see
   * {@link Pauses#pause(Function, Function, PauseType)}.
   *
   * @param min the pause minimum
   * @param max the pause maximum
   * @param pauseType the type of pause
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pause(
      @NonNull Function<Session, Duration> min,
      @NonNull Function<Session, Duration> max,
      @NonNull PauseType pauseType) {
    return ChainBuilder.EMPTY.pause(min, max, pauseType);
  }

  /**
   * Bootstrap a new ChainBuilder with a pace action, see {@link Paces#pace(long)}.
   *
   * @param duration the duration of the pace in seconds
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pace(long duration) {
    return ChainBuilder.EMPTY.pace(duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a pace action, see {@link Paces#pace(long, String)}.
   *
   * @param duration the duration of the pace in seconds
   * @param counterName the name of the loop counter, as stored in the {@link Session}
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pace(long duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.pace(duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a pace action, see {@link Paces#pace(Duration)}.
   *
   * @param duration the duration of the pace
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pace(@NonNull Duration duration) {
    return ChainBuilder.EMPTY.pace(duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a pace action, see {@link Paces#pace(Duration, String)}.
   *
   * @param duration the duration of the pace
   * @param counterName the name of the loop counter, as stored in the {@link Session}
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pace(
      @NonNull Duration duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.pace(duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a pace action with a Gatling Expression Language duration,
   * see {@link Paces#pace(String)}.
   *
   * @param duration the duration of the pace
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pace(@NonNull String duration) {
    return ChainBuilder.EMPTY.pace(duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a pace action with a pace action with a Gatling Expression
   * Language duration, see {@link Paces#pace(String, String)}.
   *
   * @param duration the duration of the pace
   * @param counterName the name of the loop counter, as stored in the {@link Session}
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pace(@NonNull String duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.pace(duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a pace action, see {@link Paces#pace(Function)}.
   *
   * @param duration the duration of the pace
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pace(@NonNull Function<Session, Duration> duration) {
    return ChainBuilder.EMPTY.pace(duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a pace action, see {@link Paces#pace(Function, String)}.
   *
   * @param duration the duration of the pace
   * @param counterName the name of the loop counter, as stored in the {@link Session}
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pace(
      @NonNull Function<Session, Duration> duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.pace(duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a pace action with a random duration between 2 defined
   * limits, see {@link Paces#pace(long, long)}.
   *
   * @param min the minimum duration of the pace in seconds
   * @param max the maximum duration of the pace in seconds
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pace(long min, long max) {
    return ChainBuilder.EMPTY.pace(min, max);
  }

  /**
   * Bootstrap a new ChainBuilder with a pace action with a random duration between 2 defined
   * limits, see {@link Paces#pace(long, long, String)}.
   *
   * @param min the minimum duration of the pace in seconds
   * @param max the maximum duration of the pace in seconds
   * @param counterName the name of the loop counter, as stored in the {@link Session}
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pace(long min, long max, @NonNull String counterName) {
    return ChainBuilder.EMPTY.pace(min, max, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a pace action with a random duration between 2 defined
   * limits, see {@link Paces#pace(Duration, Duration)}.
   *
   * @param min the minimum duration of the pace
   * @param max the maximum duration of the pace
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pace(@NonNull Duration min, @NonNull Duration max) {
    return ChainBuilder.EMPTY.pace(min, max);
  }

  /**
   * Bootstrap a new ChainBuilder with a pace action with a random duration between 2 defined
   * limits, see {@link Paces#pace(Duration, Duration, String)}.
   *
   * @param min the minimum duration of the pace
   * @param max the maximum duration of the pace
   * @param counterName the name of the loop counter, as stored in the {@link Session}
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pace(
      @NonNull Duration min, @NonNull Duration max, @NonNull String counterName) {
    return ChainBuilder.EMPTY.pace(min, max, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a pace action with a random duration between 2 defined
   * limits, see {@link Paces#pace(String, String, String)}.
   *
   * @param min the minimum duration of the pace as a Gatling Expression Language string
   * @param max the maximum duration of the pace as a Gatling Expression Language string
   * @param counterName the name of the loop counter, as stored in the {@link Session}
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pace(
      @NonNull String min, @NonNull String max, @NonNull String counterName) {
    return ChainBuilder.EMPTY.pace(min, max, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a pace action with a random duration between 2 defined
   * limits, see {@link Paces#pace(Function, Function)}.
   *
   * @param min the minimum duration of the pace
   * @param max the maximum duration of the pace
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pace(
      @NonNull Function<Session, Duration> min, Function<Session, Duration> max) {
    return ChainBuilder.EMPTY.pace(min, max);
  }

  /**
   * Bootstrap a new ChainBuilder with a pace action with a random duration between 2 defined
   * limits, see {@link Paces#pace(Function, Function, String)}.
   *
   * @param min the minimum duration of the pace
   * @param max the maximum duration of the pace
   * @param counterName the name of the loop counter, as stored in the {@link Session}
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder pace(
      @NonNull Function<Session, Duration> min,
      @NonNull Function<Session, Duration> max,
      @NonNull String counterName) {
    return ChainBuilder.EMPTY.pace(min, max, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a rendez-vous action, see {@link RendezVous#rendezVous(int)}.
   *
   * @param users the number of users that have to wait
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder rendezVous(int users) {
    return ChainBuilder.EMPTY.rendezVous(users);
  }

  /**
   * Bootstrap a new ChainBuilder with a rendez-vous action, see {@link RendezVous#rendezVous(int,
   * long)}.
   *
   * @param users the number of users that have to wait
   * @param timeout the maximum time in seconds the first user of a batch waits
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder rendezVous(int users, long timeout) {
    return ChainBuilder.EMPTY.rendezVous(users, timeout);
  }

  /**
   * Bootstrap a new ChainBuilder with a rendez-vous action, see {@link RendezVous#rendezVous(int,
   * Duration)}.
   *
   * @param users the number of users that have to wait
   * @param timeout the maximum time the first user of a batch waits
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder rendezVous(int users, @NonNull Duration timeout) {
    return ChainBuilder.EMPTY.rendezVous(users, timeout);
  }

  ////////// StructureBuilder.Feeds

  /**
   * Bootstrap a new ChainBuilder with a feed action, see {@link Feeds#feed(Supplier)}.
   *
   * @param feederBuilder a supplier so that the underlying {@link Iterator} can be lazily loaded.
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder feed(
      @NonNull Supplier<Iterator<Map<String, Object>>> feederBuilder) {
    return ChainBuilder.EMPTY.feed(feederBuilder);
  }

  /**
   * Bootstrap a new ChainBuilder with a feed action, see {@link Feeds#feed(Supplier)}.
   *
   * @param feederBuilder a supplier so that the underlying {@link Iterator} can be lazily loaded.
   * @param numberOfRecords the number of records to poll from the feeder at once
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder feed(
      @NonNull Supplier<Iterator<Map<String, Object>>> feederBuilder, int numberOfRecords) {
    return ChainBuilder.EMPTY.feed(feederBuilder, numberOfRecords);
  }

  /**
   * Bootstrap a new ChainBuilder with a feed action, see {@link Feeds#feed(Supplier)}.
   *
   * @param feederBuilder a supplier so that the underlying {@link Iterator} can be lazily loaded.
   * @param numberOfRecords the number of records to poll from the feeder at once
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder feed(
      @NonNull Supplier<Iterator<Map<String, Object>>> feederBuilder, String numberOfRecords) {
    return ChainBuilder.EMPTY.feed(feederBuilder, numberOfRecords);
  }

  /**
   * Bootstrap a new ChainBuilder with a feed action, see {@link Feeds#feed(Supplier)}.
   *
   * @param feederBuilder a supplier so that the underlying {@link Iterator} can be lazily loaded.
   * @param numberOfRecords the number of records to poll from the feeder at once
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder feed(
      @NonNull Supplier<Iterator<Map<String, Object>>> feederBuilder,
      Function<Session, Integer> numberOfRecords) {
    return ChainBuilder.EMPTY.feed(feederBuilder, numberOfRecords);
  }

  /**
   * Bootstrap a new ChainBuilder with a feed action, see {@link Feeds#feed(Iterator)}.
   *
   * @param feeder a source of records.
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder feed(@NonNull Iterator<Map<String, Object>> feeder) {
    return ChainBuilder.EMPTY.feed(feeder);
  }

  /**
   * Bootstrap a new ChainBuilder with a feed action, see {@link Feeds#feed(Iterator)}.
   *
   * @param feeder a source of records.
   * @param numberOfRecords the number of records to poll from the feeder at once
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder feed(
      @NonNull Iterator<Map<String, Object>> feeder, int numberOfRecords) {
    return ChainBuilder.EMPTY.feed(feeder, numberOfRecords);
  }

  /**
   * Bootstrap a new ChainBuilder with a feed action, see {@link Feeds#feed(Iterator)}.
   *
   * @param feeder a source of records.
   * @param numberOfRecords the number of records to poll from the feeder at once
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder feed(
      @NonNull Iterator<Map<String, Object>> feeder, String numberOfRecords) {
    return ChainBuilder.EMPTY.feed(feeder, numberOfRecords);
  }

  /**
   * Bootstrap a new ChainBuilder with a feed action, see {@link Feeds#feed(Iterator)}.
   *
   * @param feeder a source of records.
   * @param numberOfRecords the number of records to poll from the feeder at once
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder feed(
      @NonNull Iterator<Map<String, Object>> feeder, Function<Session, Integer> numberOfRecords) {
    return ChainBuilder.EMPTY.feed(feeder, numberOfRecords);
  }

  /**
   * Bootstrap a new ChainBuilder with a feed action, see {@link Feeds#feed(FeederBuilder)}.
   *
   * @param feederBuilder a source of records.
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder feed(@NonNull FeederBuilder<?> feederBuilder) {
    return ChainBuilder.EMPTY.feed(feederBuilder);
  }

  /**
   * Bootstrap a new ChainBuilder with a feed action, see {@link Feeds#feed(FeederBuilder)}.
   *
   * @param feederBuilder a source of records.
   * @param numberOfRecords the number of records to poll from the feeder at once
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder feed(
      @NonNull FeederBuilder<?> feederBuilder, int numberOfRecords) {
    return ChainBuilder.EMPTY.feed(feederBuilder, numberOfRecords);
  }

  /**
   * Bootstrap a new ChainBuilder with a feed action, see {@link Feeds#feed(FeederBuilder)}.
   *
   * @param feederBuilder a source of records.
   * @param numberOfRecords the number of records to poll from the feeder at once
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder feed(
      @NonNull FeederBuilder<?> feederBuilder, String numberOfRecords) {
    return ChainBuilder.EMPTY.feed(feederBuilder, numberOfRecords);
  }

  /**
   * Bootstrap a new ChainBuilder with a feed action, see {@link Feeds#feed(FeederBuilder)}.
   *
   * @param feederBuilder a source of records.
   * @param numberOfRecords the number of records to poll from the feeder at once
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder feed(
      @NonNull FeederBuilder<?> feederBuilder, Function<Session, Integer> numberOfRecords) {
    return ChainBuilder.EMPTY.feed(feederBuilder, numberOfRecords);
  }

  ////////// StructureBuilder.Loops
  /**
   * Bootstrap a new ChainBuilder with a repeat loop, see {@link Repeat#repeat(int)}.
   *
   * @param times the number of iterations
   * @return the next DSL step
   */
  public static Repeat.@NonNull On<ChainBuilder> repeat(int times) {
    return ChainBuilder.EMPTY.repeat(times);
  }

  /**
   * Bootstrap a new ChainBuilder with a repeat loop, see {@link Repeat#repeat(int, String)}.
   *
   * @param times the number of iterations
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static Repeat.@NonNull On<ChainBuilder> repeat(int times, @NonNull String counterName) {
    return ChainBuilder.EMPTY.repeat(times, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a repeat loop, see {@link Repeat#repeat(String)}.
   *
   * @param times the number of iterations as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static Repeat.@NonNull On<ChainBuilder> repeat(@NonNull String times) {
    return ChainBuilder.EMPTY.repeat(times);
  }

  /**
   * Bootstrap a new ChainBuilder with a repeat loop, see {@link Repeat#repeat(String, String)}.
   *
   * @param times the number of iterations as a Gatling Expression Language String
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static Repeat.@NonNull On<ChainBuilder> repeat(
      @NonNull String times, @NonNull String counterName) {
    return ChainBuilder.EMPTY.repeat(times, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a repeat loop, see {@link Repeat#repeat(Function)}.
   *
   * @param times the number of iterations
   * @return the next DSL step
   */
  public static Repeat.@NonNull On<ChainBuilder> repeat(@NonNull Function<Session, Integer> times) {
    return ChainBuilder.EMPTY.repeat(times);
  }

  /**
   * Bootstrap a new ChainBuilder with a repeat loop, see {@link Repeat#repeat(Function, String)}.
   *
   * @param times the number of iterations
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static Repeat.@NonNull On<ChainBuilder> repeat(
      @NonNull Function<Session, Integer> times, @NonNull String counterName) {
    return ChainBuilder.EMPTY.repeat(times, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a foreach loop, see {@link ForEach#foreach(List, String)}.
   *
   * @param seq the list to iterate over
   * @param attributeName the key to store the current element
   * @return the next DSL step
   */
  public static ForEach.@NonNull On<ChainBuilder> foreach(
      @NonNull List<?> seq, String attributeName) {
    return ChainBuilder.EMPTY.foreach(seq, attributeName);
  }

  /**
   * Bootstrap a new ChainBuilder with a foreach loop, see {@link ForEach#foreach(List, String,
   * String)}.
   *
   * @param seq the list to iterate over
   * @param attributeName the key to store the current element
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static ForEach.@NonNull On<ChainBuilder> foreach(
      @NonNull List<?> seq, String attributeName, @NonNull String counterName) {
    return ChainBuilder.EMPTY.foreach(seq, attributeName, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a foreach loop, see {@link ForEach#foreach(String, String)}.
   *
   * @param seq the list to iterate over as a Gatling Expression Language String
   * @param attributeName the key to store the current element
   * @return the next DSL step
   */
  public static ForEach.@NonNull On<ChainBuilder> foreach(
      @NonNull String seq, String attributeName) {
    return ChainBuilder.EMPTY.foreach(seq, attributeName);
  }

  /**
   * Bootstrap a new ChainBuilder with a foreach loop, see {@link ForEach#foreach(String, String,
   * String)}.
   *
   * @param seq the list to iterate over as a Gatling Expression Language String
   * @param attributeName the key to store the current element
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static ForEach.@NonNull On<ChainBuilder> foreach(
      @NonNull String seq, String attributeName, @NonNull String counterName) {
    return ChainBuilder.EMPTY.foreach(seq, attributeName, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a foreach loop, see {@link ForEach#foreach(Function,
   * String)}.
   *
   * @param seq the list to iterate over
   * @param attributeName the key to store the current element
   * @return the next DSL step
   */
  public static ForEach.@NonNull On<ChainBuilder> foreach(
      @NonNull Function<Session, List<?>> seq, @NonNull String attributeName) {
    return ChainBuilder.EMPTY.foreach(seq, attributeName);
  }

  /**
   * Bootstrap a new ChainBuilder with a foreach loop, see {@link ForEach#foreach(Function, String,
   * String)}.
   *
   * @param seq the list to iterate over
   * @param attributeName the key to store the current element
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static ForEach.@NonNull On<ChainBuilder> foreach(
      @NonNull Function<Session, List<?>> seq,
      @NonNull String attributeName,
      @NonNull String counterName) {
    return ChainBuilder.EMPTY.foreach(seq, attributeName, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(long)}.
   *
   * @param duration the loop duration in seconds
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(long duration) {
    return ChainBuilder.EMPTY.during(duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(long, boolean)}.
   *
   * @param duration the loop duration in seconds
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(long duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.during(duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(long, String)}.
   *
   * @param duration the loop duration in seconds
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(
      long duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.during(duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(long, String,
   * boolean)}.
   *
   * @param duration the loop duration in seconds
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(
      long duration, @NonNull String counterName, boolean exitASAP) {
    return ChainBuilder.EMPTY.during(duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(Duration)}.
   *
   * @param duration the loop duration
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(@NonNull Duration duration) {
    return ChainBuilder.EMPTY.during(duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(Duration, boolean)}.
   *
   * @param duration the loop duration
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(
      @NonNull Duration duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.during(duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(Duration, String)}.
   *
   * @param duration the loop duration
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(
      @NonNull Duration duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.during(duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(Duration, String,
   * boolean)}.
   *
   * @param duration the loop duration
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(
      @NonNull Duration duration, @NonNull String counterName, boolean exitASAP) {
    return ChainBuilder.EMPTY.during(duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(String)}.
   *
   * @param duration the loop duration as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(@NonNull String duration) {
    return ChainBuilder.EMPTY.during(duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(String, boolean)}.
   *
   * @param duration the loop duration as a Gatling Expression Language String
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(
      @NonNull String duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.during(duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(String, String)}.
   *
   * @param duration the loop duration as a Gatling Expression Language String
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(
      @NonNull String duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.during(duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(String, String,
   * boolean)}.
   *
   * @param duration the loop duration as a Gatling Expression Language String
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(
      @NonNull String duration, @NonNull String counterName, boolean exitASAP) {
    return ChainBuilder.EMPTY.during(duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(Function)}.
   *
   * @param duration the loop duration as a function
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(
      @NonNull Function<Session, Duration> duration) {
    return ChainBuilder.EMPTY.during(duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(Function, boolean)}.
   *
   * @param duration the loop duration as a function
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(
      @NonNull Function<Session, Duration> duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.during(duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(Function, String)}.
   *
   * @param duration the loop duration as a function
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(
      @NonNull Function<Session, Duration> duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.during(duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a during loop, see {@link During#during(Function, String,
   * boolean)}.
   *
   * @param duration the loop duration as a function
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static During.@NonNull On<ChainBuilder> during(
      @NonNull Function<Session, Duration> duration,
      @NonNull String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.during(duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a forever loop, see {@link Forever#forever()}.
   *
   * @return the next DSL step
   */
  public static Forever.@NonNull On<ChainBuilder> forever() {
    return ChainBuilder.EMPTY.forever();
  }

  /**
   * Bootstrap a new ChainBuilder with a forever loop, see {@link Forever#forever(String)}.
   *
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static Forever.@NonNull On<ChainBuilder> forever(@NonNull String counterName) {
    return ChainBuilder.EMPTY.forever(counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAs loop, see {@link AsLongAs#asLongAs(String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static AsLongAs.@NonNull On<ChainBuilder> asLongAs(@NonNull String condition) {
    return ChainBuilder.EMPTY.asLongAs(condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAs loop, see {@link AsLongAs#asLongAs(String,
   * String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static AsLongAs.@NonNull On<ChainBuilder> asLongAs(
      @NonNull String condition, @NonNull String counterName) {
    return ChainBuilder.EMPTY.asLongAs(condition, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAs loop, see {@link AsLongAs#asLongAs(String,
   * boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAs.@NonNull On<ChainBuilder> asLongAs(
      @NonNull String condition, boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAs(condition, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAs loop, see {@link AsLongAs#asLongAs(String, String,
   * boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAs.@NonNull On<ChainBuilder> asLongAs(
      @NonNull String condition, @NonNull String counterName, boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAs(condition, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAs loop, see {@link AsLongAs#asLongAs(Function)}.
   *
   * @param condition the loop condition as a function
   * @return the next DSL step
   */
  public static AsLongAs.@NonNull On<ChainBuilder> asLongAs(
      @NonNull Function<Session, Boolean> condition) {
    return ChainBuilder.EMPTY.asLongAs(condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAs loop, see {@link AsLongAs#asLongAs(Function,
   * String)}.
   *
   * @param condition the loop condition as a function
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static AsLongAs.@NonNull On<ChainBuilder> asLongAs(
      @NonNull Function<Session, Boolean> condition, @NonNull String counterName) {
    return ChainBuilder.EMPTY.asLongAs(condition, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAs loop, see {@link AsLongAs#asLongAs(Function,
   * boolean)}.
   *
   * @param condition the loop condition as a function
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAs.@NonNull On<ChainBuilder> asLongAs(
      @NonNull Function<Session, Boolean> condition, boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAs(condition, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAs loop, see {@link AsLongAs#asLongAs(Function,
   * String, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAs.@NonNull On<ChainBuilder> asLongAs(
      @NonNull Function<Session, Boolean> condition,
      @NonNull String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAs(condition, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhile loop, see {@link DoWhile#doWhile(String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static DoWhile.@NonNull On<ChainBuilder> doWhile(@NonNull String condition) {
    return ChainBuilder.EMPTY.doWhile(condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhile loop, see {@link DoWhile#doWhile(String, String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static DoWhile.@NonNull On<ChainBuilder> doWhile(
      @NonNull String condition, @NonNull String counterName) {
    return ChainBuilder.EMPTY.doWhile(condition, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhile loop, see {@link DoWhile#doWhile(Function)}.
   *
   * @param condition the loop condition as a function
   * @return the next DSL step
   */
  public static DoWhile.@NonNull On<ChainBuilder> doWhile(
      @NonNull Function<Session, Boolean> condition) {
    return ChainBuilder.EMPTY.doWhile(condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhile loop, see {@link DoWhile#doWhile(Function,
   * String)}.
   *
   * @param condition the loop condition as a function
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static DoWhile.@NonNull On<ChainBuilder> doWhile(
      @NonNull Function<Session, Boolean> condition, @NonNull String counterName) {
    return ChainBuilder.EMPTY.doWhile(condition, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition, @NonNull String duration) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration in seconds
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition, long duration) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition, @NonNull Duration duration) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition, @NonNull Function<Session, Duration> duration) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String, String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration as a Gatling Expression Language String
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition, @NonNull String duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String, String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration in seconds
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition, long duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String, String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition, @NonNull Duration duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String, String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration function
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition,
      @NonNull Function<Session, Duration> duration,
      @NonNull String counterName) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration as a Gatling Expression Language String
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition, @NonNull String duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration in seconds
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition, long duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition, @NonNull Duration duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration function
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition, @NonNull Function<Session, Duration> duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String, String, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration as a Gatling Expression Language String
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition,
      @NonNull String duration,
      @NonNull String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String, String, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration in seconds
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition, long duration, @NonNull String counterName, boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String, String, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition,
      @NonNull Duration duration,
      @NonNull String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(String, String, String, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration function
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull String condition,
      @NonNull Function<Session, Duration> duration,
      @NonNull String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, String)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition, @NonNull String duration) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, Function)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a function
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull Function<Session, Duration> duration) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, Function)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration in seconds
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition, long duration) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, Function)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition, @NonNull Duration duration) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, String, String)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a Gatling Expression Language String
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull String duration,
      @NonNull String counterName) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, Function, String)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a function
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull Function<Session, Duration> duration,
      @NonNull String counterName) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, Function, String)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration in seconds
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition, long duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, Function, String)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull Duration duration,
      @NonNull String counterName) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, String, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a Gatling Expression Language String
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition, @NonNull String duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, Function, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a function
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull Function<Session, Duration> duration,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, Function, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration in seconds
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition, long duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, Function, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition, @NonNull Duration duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, String, String, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a Gatling Expression Language String
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull String duration,
      @NonNull String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, Function, String, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a function
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull Function<Session, Duration> duration,
      @NonNull String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, Function, String, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration in seconds
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition,
      long duration,
      @NonNull String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a asLongAsDuring loop, see {@link
   * AsLongAsDuring#asLongAsDuring(Function, Function, String, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static AsLongAsDuring.@NonNull On<ChainBuilder> asLongAsDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull Duration duration,
      @NonNull String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.asLongAsDuring(condition, duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(String, String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition, @NonNull String duration) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration in seconds
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition, long duration) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition, @NonNull Duration duration) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration function
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition, @NonNull Function<Session, Duration> duration) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(String, String, String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration as a Gatling Expression Language String
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition, @NonNull String duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration in seconds
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition, long duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition, @NonNull Duration duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, String)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration function
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition,
      @NonNull Function<Session, Duration> duration,
      @NonNull String counterName) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(String, String, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration as a Gatling Expression Language String
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition, @NonNull String duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration in seconds
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition, long duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition, @NonNull Duration duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration function
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition, @NonNull Function<Session, Duration> duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(String, String, String, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration as a Gatling Expression Language String
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition,
      @NonNull String duration,
      @NonNull String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, String, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration in seconds
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition, long duration, @NonNull String counterName, boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, String, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition,
      @NonNull Duration duration,
      @NonNull String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, String, boolean)}.
   *
   * @param condition the loop condition as a Gatling Expression Language String
   * @param duration the loop max duration function
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull String condition,
      @NonNull Function<Session, Duration> duration,
      @NonNull String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, String)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition, @NonNull String duration) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a function
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull Function<Session, Duration> duration) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration in seconds
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition, long duration) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition, @NonNull Duration duration) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, String, String)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a Gatling Expression Language String
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull String duration,
      @NonNull String counterName) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, String)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a function
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull Function<Session, Duration> duration,
      @NonNull String counterName) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, String)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration in seconds
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition, long duration, @NonNull String counterName) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, String)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull Duration duration,
      @NonNull String counterName) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, String, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a Gatling Expression Language String
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition, @NonNull String duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a function
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull Function<Session, Duration> duration,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration in seconds
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition, long duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition, @NonNull Duration duration, boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, String, String, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a Gatling Expression Language String
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull String duration,
      @NonNull String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, String, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration as a function
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull Function<Session, Duration> duration,
      String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, String, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration in seconds
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition,
      long duration,
      String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName, exitASAP);
  }

  /**
   * Bootstrap a new ChainBuilder with a doWhileDuring loop, see {@link
   * DoWhileDuring#doWhileDuring(Function, Function, String, boolean)}.
   *
   * @param condition the loop condition as a function
   * @param duration the loop max duration
   * @param counterName the name of the loop counter
   * @param exitASAP if the loop must be interrupted
   * @return the next DSL step
   */
  public static DoWhileDuring.@NonNull On<ChainBuilder> doWhileDuring(
      @NonNull Function<Session, Boolean> condition,
      @NonNull Duration duration,
      String counterName,
      boolean exitASAP) {
    return ChainBuilder.EMPTY.doWhileDuring(condition, duration, counterName, exitASAP);
  }

  ////////// StructureBuilder.ConditionalStatements
  /**
   * Bootstrap a new ChainBuilder with a doIf block, see {@link DoIf#doIf(String)}.
   *
   * @param condition the condition as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static DoIf.@NonNull Then<ChainBuilder> doIf(@NonNull String condition) {
    return ChainBuilder.EMPTY.doIf(condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a doIf block, see {@link DoIf#doIf(Function)}.
   *
   * @param condition the condition as a function
   * @return the next DSL step
   */
  public static DoIf.@NonNull Then<ChainBuilder> doIf(
      @NonNull Function<Session, Boolean> condition) {
    return ChainBuilder.EMPTY.doIf(condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a doIfOrElse block, see {@link
   * DoIfOrElse#doIfOrElse(String)}.
   *
   * @param condition the condition as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static DoIfOrElse.@NonNull Then<ChainBuilder> doIfOrElse(@NonNull String condition) {
    return ChainBuilder.EMPTY.doIfOrElse(condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a doIfOrElse block, see {@link
   * DoIfOrElse#doIfOrElse(Function)}.
   *
   * @param condition the condition as a function
   * @return the next DSL step
   */
  public static DoIfOrElse.@NonNull Then<ChainBuilder> doIfOrElse(
      @NonNull Function<Session, Boolean> condition) {
    return ChainBuilder.EMPTY.doIfOrElse(condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a doIfEquals block, see {@link DoIfEquals#doIfEquals(String,
   * String)}.
   *
   * @param actual the actual value as a Gatling Expression Language String
   * @param expected the expected value as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static DoIfEquals.@NonNull Then<ChainBuilder> doIfEquals(
      @NonNull String actual, @NonNull String expected) {
    return ChainBuilder.EMPTY.doIfEquals(actual, expected);
  }

  /**
   * Bootstrap a new ChainBuilder with a doIfEquals block, see {@link DoIfEquals#doIfEquals(String,
   * Object)}.
   *
   * @param actual the actual value as a Gatling Expression Language String
   * @param expected the expected value as a static value
   * @return the next DSL step
   */
  public static DoIfEquals.@NonNull Then<ChainBuilder> doIfEquals(
      @NonNull String actual, @NonNull Object expected) {
    return ChainBuilder.EMPTY.doIfEquals(actual, expected);
  }

  /**
   * Bootstrap a new ChainBuilder with a doIfEquals block, see {@link DoIfEquals#doIfEquals(String,
   * Function)}.
   *
   * @param actual the actual value as a Gatling Expression Language String
   * @param expected the expected value as a function
   * @return the next DSL step
   */
  public static DoIfEquals.@NonNull Then<ChainBuilder> doIfEquals(
      @NonNull String actual, @NonNull Function<Session, Object> expected) {
    return ChainBuilder.EMPTY.doIfEquals(actual, expected);
  }

  /**
   * Bootstrap a new ChainBuilder with a doIfEquals block, see {@link
   * DoIfEquals#doIfEquals(Function, String)}.
   *
   * @param actual the actual value as a function
   * @param expected the expected value as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static DoIfEquals.@NonNull Then<ChainBuilder> doIfEquals(
      @NonNull Function<Session, Object> actual, @NonNull String expected) {
    return ChainBuilder.EMPTY.doIfEquals(actual, expected);
  }

  /**
   * Bootstrap a new ChainBuilder with a doIfEquals block, see {@link
   * DoIfEquals#doIfEquals(Function, Object)}.
   *
   * @param actual the actual value as a function
   * @param expected the expected value as a static value
   * @return the next DSL step
   */
  public static DoIfEquals.@NonNull Then<ChainBuilder> doIfEquals(
      @NonNull Function<Session, Object> actual, Object expected) {
    return ChainBuilder.EMPTY.doIfEquals(actual, expected);
  }

  /**
   * Bootstrap a new ChainBuilder with a doIfEquals block, see {@link
   * DoIfEquals#doIfEquals(Function, Function)}.
   *
   * @param actual the actual value as a function
   * @param expected the expected value as a function
   * @return the next DSL step
   */
  public static DoIfEquals.@NonNull Then<ChainBuilder> doIfEquals(
      @NonNull Function<Session, Object> actual, @NonNull Function<Session, Object> expected) {
    return ChainBuilder.EMPTY.doIfEquals(actual, expected);
  }

  /**
   * Bootstrap a new ChainBuilder with a doIfEqualsOrElse block, see {@link
   * DoIfEqualsOrElse#doIfEqualsOrElse(String, String)}.
   *
   * @param actual the actual value as a Gatling Expression Language String
   * @param expected the expected value as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static DoIfEqualsOrElse.@NonNull Then<ChainBuilder> doIfEqualsOrElse(
      String actual, String expected) {
    return ChainBuilder.EMPTY.doIfEqualsOrElse(actual, expected);
  }

  /**
   * Bootstrap a new ChainBuilder with a doIfEqualsOrElse block, see {@link
   * DoIfEqualsOrElse#doIfEqualsOrElse(String, Object)}.
   *
   * @param actual the actual value as a Gatling Expression Language String
   * @param expected the expected value as a static value
   * @return the next DSL step
   */
  public static DoIfEqualsOrElse.@NonNull Then<ChainBuilder> doIfEqualsOrElse(
      @NonNull String actual, @NonNull Object expected) {
    return ChainBuilder.EMPTY.doIfEqualsOrElse(actual, expected);
  }

  /**
   * Bootstrap a new ChainBuilder with a doIfEqualsOrElse block, see {@link
   * DoIfEqualsOrElse#doIfEqualsOrElse(String, Function)}.
   *
   * @param actual the actual value as a Gatling Expression Language String
   * @param expected the expected value as a function
   * @return the next DSL step
   */
  public static DoIfEqualsOrElse.@NonNull Then<ChainBuilder> doIfEqualsOrElse(
      @NonNull String actual, @NonNull Function<Session, Object> expected) {
    return ChainBuilder.EMPTY.doIfEqualsOrElse(actual, expected);
  }

  /**
   * Bootstrap a new ChainBuilder with a doIfEqualsOrElse block, see {@link
   * DoIfEqualsOrElse#doIfEqualsOrElse(Function, String)}.
   *
   * @param actual the actual value as a function
   * @param expected the expected value as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static DoIfEqualsOrElse.@NonNull Then<ChainBuilder> doIfEqualsOrElse(
      @NonNull Function<Session, Object> actual, @NonNull String expected) {
    return ChainBuilder.EMPTY.doIfEqualsOrElse(actual, expected);
  }

  /**
   * Bootstrap a new ChainBuilder with a doIfEqualsOrElse block, see {@link
   * DoIfEqualsOrElse#doIfEqualsOrElse(Function, Object)}.
   *
   * @param actual the actual value as a function
   * @param expected the expected value as a static value
   * @return the next DSL step
   */
  public static DoIfEqualsOrElse.@NonNull Then<ChainBuilder> doIfEqualsOrElse(
      @NonNull Function<Session, Object> actual, @NonNull Object expected) {
    return ChainBuilder.EMPTY.doIfEqualsOrElse(actual, expected);
  }

  /**
   * Bootstrap a new ChainBuilder with a doIfEqualsOrElse block, see {@link
   * DoIfEqualsOrElse#doIfEqualsOrElse(Function, Function)}.
   *
   * @param actual the actual value as a function
   * @param expected the expected value as a function
   * @return the next DSL step
   */
  public static DoIfEqualsOrElse.@NonNull Then<ChainBuilder> doIfEqualsOrElse(
      @NonNull Function<Session, Object> actual, @NonNull Function<Session, Object> expected) {
    return ChainBuilder.EMPTY.doIfEqualsOrElse(actual, expected);
  }

  /**
   * Bootstrap a new ChainBuilder with a doSwitch block, see {@link DoSwitch#doSwitch(String)}.
   *
   * @param actual the actual value as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static DoSwitch.@NonNull On<ChainBuilder> doSwitch(@NonNull String actual) {
    return ChainBuilder.EMPTY.doSwitch(actual);
  }

  /**
   * Bootstrap a new ChainBuilder with a doSwitch block, see {@link DoSwitch#doSwitch(Function)}.
   *
   * @param actual the actual value as a function
   * @return the next DSL step
   */
  public static DoSwitch.@NonNull On<ChainBuilder> doSwitch(
      @NonNull Function<Session, Object> actual) {
    return ChainBuilder.EMPTY.doSwitch(actual);
  }

  /**
   * Bootstrap a new ChainBuilder with a doSwitchOrElse block, see {@link
   * DoSwitchOrElse#doSwitchOrElse(String)}.
   *
   * @param actual the actual value as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static DoSwitchOrElse.@NonNull On<ChainBuilder> doSwitchOrElse(@NonNull String actual) {
    return ChainBuilder.EMPTY.doSwitchOrElse(actual);
  }

  /**
   * Bootstrap a new ChainBuilder with a doSwitchOrElse block, see {@link
   * DoSwitchOrElse#doSwitchOrElse(Function)}.
   *
   * @param actual the actual value as a function
   * @return the next DSL step
   */
  public static DoSwitchOrElse.@NonNull On<ChainBuilder> doSwitchOrElse(
      @NonNull Function<Session, Object> actual) {
    return ChainBuilder.EMPTY.doSwitchOrElse(actual);
  }

  /**
   * Bootstrap a new ChainBuilder with a randomSwitch block.
   *
   * @return the next DSL step
   */
  public static RandomSwitch.@NonNull On<ChainBuilder> randomSwitch() {
    return ChainBuilder.EMPTY.randomSwitch();
  }

  /**
   * Bootstrap a new ChainBuilder with a randomSwitchOrElse block, see {@link
   * RandomSwitchOrElse#randomSwitchOrElse}.
   *
   * @return the next DSL step
   */
  public static RandomSwitchOrElse.@NonNull On<ChainBuilder> randomSwitchOrElse() {
    return ChainBuilder.EMPTY.randomSwitchOrElse();
  }

  /**
   * Bootstrap a new ChainBuilder with a uniformRandomSwitch block, see {@link
   * UniformRandomSwitch#uniformRandomSwitch}.
   *
   * @return the next DSL step
   */
  public static UniformRandomSwitch.@NonNull On<ChainBuilder> uniformRandomSwitch() {
    return ChainBuilder.EMPTY.uniformRandomSwitch();
  }

  /**
   * Bootstrap a new ChainBuilder with a roundRobinSwitch block, see {@link
   * RoundRobinSwitch#roundRobinSwitch}.
   *
   * @return the next DSL step
   */
  public static RoundRobinSwitch.@NonNull On<ChainBuilder> roundRobinSwitch() {
    return ChainBuilder.EMPTY.roundRobinSwitch();
  }

  ////////// StructureBuilder.Errors
  /**
   * Bootstrap a new ChainBuilder with a exitBlockOnFail block, see {@link
   * Errors#exitBlockOnFail()}.
   *
   * @return a new ChainBuilder
   */
  public static Errors.@NonNull ExitBlockOnFail<ChainBuilder> exitBlockOnFail() {
    return ChainBuilder.EMPTY.exitBlockOnFail();
  }

  /**
   * Bootstrap a new ChainBuilder with a tryMax block, see {@link Errors#tryMax(int)}.
   *
   * @param times the maximum number of times to try to execute the chain successfully, expressed as
   *     a static value
   * @return the next DSL step
   */
  public static Errors.@NonNull TryMax<ChainBuilder> tryMax(int times) {
    return ChainBuilder.EMPTY.tryMax(times);
  }

  /**
   * Bootstrap a new ChainBuilder with a tryMax block, see {@link Errors#tryMax(int, String)}.
   *
   * @param times the maximum number of times to try to execute the chain successfully, expressed as
   *     a static value
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static Errors.@NonNull TryMax<ChainBuilder> tryMax(
      int times, @NonNull String counterName) {
    return ChainBuilder.EMPTY.tryMax(times, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a tryMax block, see {@link Errors#tryMax(String)}.
   *
   * @param times the maximum number of times to try to execute the chain successfully, expressed as
   *     a Gatling Expression Language String
   * @return the next DSL step
   */
  public static Errors.@NonNull TryMax<ChainBuilder> tryMax(@NonNull String times) {
    return ChainBuilder.EMPTY.tryMax(times);
  }

  /**
   * Bootstrap a new ChainBuilder with a tryMax block, see {@link Errors#tryMax(String, String)}.
   *
   * @param times the maximum number of times to try to execute the chain successfully, expressed as
   *     a Gatling Expression Language String
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static Errors.@NonNull TryMax<ChainBuilder> tryMax(
      @NonNull String times, @NonNull String counterName) {
    return ChainBuilder.EMPTY.tryMax(times, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a tryMax block, see {@link Errors#tryMax(Function)}.
   *
   * @param times the maximum number of times to try to execute the chain successfully, expressed as
   *     a function
   * @return the next DSL step
   */
  public static Errors.@NonNull TryMax<ChainBuilder> tryMax(
      @NonNull Function<Session, Integer> times) {
    return ChainBuilder.EMPTY.tryMax(times);
  }

  /**
   * Bootstrap a new ChainBuilder with a tryMax block, see {@link Errors#tryMax(Function, String)}.
   *
   * @param times the maximum number of times to try to execute the chain successfully, expressed as
   *     a function
   * @param counterName the name of the loop counter
   * @return the next DSL step
   */
  public static Errors.@NonNull TryMax<ChainBuilder> tryMax(
      @NonNull Function<Session, Integer> times, @NonNull String counterName) {
    return ChainBuilder.EMPTY.tryMax(times, counterName);
  }

  /**
   * Bootstrap a new ChainBuilder with a exitHereIf block, see {@link Errors#exitHereIf(String)}.
   *
   * @param condition the condition to trigger the exit, expressed as Gatling Expression Language
   *     String
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder exitHereIf(@NonNull String condition) {
    return ChainBuilder.EMPTY.exitHereIf(condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a exitBlockOnFail block, see {@link
   * Errors#exitHereIf(Function)}.
   *
   * @param condition the condition to trigger the exit, expressed as Function
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder exitHereIf(@NonNull Function<Session, Boolean> condition) {
    return ChainBuilder.EMPTY.exitHereIf(condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a exitHere block, see {@link Errors#exitHere()}.
   *
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder exitHere() {
    return ChainBuilder.EMPTY.exitHere();
  }

  /**
   * Bootstrap a new ChainBuilder with a exitHereIfFailed block, see {@link
   * Errors#exitHereIfFailed()}.
   *
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder exitHereIfFailed() {
    return ChainBuilder.EMPTY.exitHereIfFailed();
  }

  /**
   * Bootstrap a new ChainBuilder with a stopLoadGenerator block, see {@link
   * Errors#stopLoadGenerator(String)}.
   *
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder stopLoadGenerator(String message) {
    return ChainBuilder.EMPTY.stopLoadGenerator(message);
  }

  /**
   * Bootstrap a new ChainBuilder with a stopLoadGenerator block, see {@link
   * Errors#stopLoadGenerator(Function)}.
   *
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder stopLoadGenerator(Function<Session, String> message) {
    return ChainBuilder.EMPTY.stopLoadGenerator(message);
  }

  /**
   * Bootstrap a new ChainBuilder with a stopLoadGeneratorIf block, see {@link
   * Errors#stopLoadGeneratorIf(Function, Function)}.
   *
   * @param message the message, expressed as a function
   * @param condition the condition to trigger the stop injector, expressed as a function
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder stopLoadGeneratorIf(
      Function<Session, String> message, @NonNull Function<Session, Boolean> condition) {
    return ChainBuilder.EMPTY.stopLoadGeneratorIf(message, condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a stopLoadGeneratorIf block, see {@link
   * Errors#stopLoadGeneratorIf(String, String)}.
   *
   * @param message the message, expressed as a Gatling Expression Language String
   * @param condition the condition to trigger the stop injector, expressed as a Gatling Expression
   *     Language String
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder stopLoadGeneratorIf(
      String message, @NonNull String condition) {
    return ChainBuilder.EMPTY.stopLoadGeneratorIf(message, condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a stopLoadGeneratorIf block, see {@link
   * Errors#stopLoadGeneratorIf(String, Function)}.
   *
   * @param message the message, expressed as a Gatling Expression Language String
   * @param condition the condition to trigger the stop injector, expressed as a function
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder stopLoadGeneratorIf(
      String message, @NonNull Function<Session, Boolean> condition) {
    return ChainBuilder.EMPTY.stopLoadGeneratorIf(message, condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a stopLoadGeneratorIf block, see {@link
   * Errors#stopLoadGeneratorIf(Function, String)}.
   *
   * @param message the message, expressed as a function
   * @param condition the condition to trigger the stop injector, expressed as a Gatling Expression
   *     Language String
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder stopLoadGeneratorIf(
      Function<Session, String> message, @NonNull String condition) {
    return ChainBuilder.EMPTY.stopLoadGeneratorIf(message, condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a crashLoadGenerator block, see {@link
   * Errors#crashLoadGenerator(String)}.
   *
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder crashLoadGenerator(String message) {
    return ChainBuilder.EMPTY.crashLoadGenerator(message);
  }

  /**
   * Bootstrap a new ChainBuilder with a crashLoadGenerator block, see {@link
   * Errors#crashLoadGenerator(Function)}.
   *
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder crashLoadGenerator(Function<Session, String> message) {
    return ChainBuilder.EMPTY.crashLoadGenerator(message);
  }

  /**
   * Bootstrap a new ChainBuilder with a crashLoadGeneratorIf block, see {@link
   * Errors#crashLoadGeneratorIf(Function, Function)}.
   *
   * @param message the message, expressed as a function
   * @param condition the condition to trigger the crash injector, expressed as a function
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder crashLoadGeneratorIf(
      Function<Session, String> message, @NonNull Function<Session, Boolean> condition) {
    return ChainBuilder.EMPTY.crashLoadGeneratorIf(message, condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a crashLoadGeneratorIf block, see {@link
   * Errors#crashLoadGeneratorIf(String, String)}.
   *
   * @param message the message, expressed as a Gatling Expression Language String
   * @param condition the condition to trigger the crash injector, expressed as a Gatling Expression
   *     Language String
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder crashLoadGeneratorIf(
      String message, @NonNull String condition) {
    return ChainBuilder.EMPTY.crashLoadGeneratorIf(message, condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a crashLoadGeneratorIf block, see {@link
   * Errors#crashLoadGeneratorIf(String, Function)}.
   *
   * @param message the message, expressed as a Gatling Expression Language String
   * @param condition the condition to trigger the crash injector, expressed as a function
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder crashLoadGeneratorIf(
      String message, @NonNull Function<Session, Boolean> condition) {
    return ChainBuilder.EMPTY.crashLoadGeneratorIf(message, condition);
  }

  /**
   * Bootstrap a new ChainBuilder with a crashLoadGeneratorIf block, see {@link
   * Errors#crashLoadGeneratorIf(Function, String)}.
   *
   * @param message the message, expressed as a function
   * @param condition the condition to trigger the crash injector, expressed as a Gatling Expression
   *     Language String
   * @return a new ChainBuilder
   */
  public static @NonNull ChainBuilder crashLoadGeneratorIf(
      Function<Session, String> message, @NonNull String condition) {
    return ChainBuilder.EMPTY.crashLoadGeneratorIf(message, condition);
  }

  ////////// StructureBuilder.Groups
  /**
   * Bootstrap a new ChainBuilder with a group block, see {@link Groups#group(String)}.
   *
   * @param name the name of the group, expressed as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static Groups.@NonNull On<ChainBuilder> group(@NonNull String name) {
    return ChainBuilder.EMPTY.group(name);
  }

  /**
   * Bootstrap a new ChainBuilder with a group block, see {@link Groups#group(Function)}.
   *
   * @param name the name of the group, expressed as a function
   * @return the next DSL step
   */
  public static Groups.@NonNull On<ChainBuilder> group(@NonNull Function<Session, String> name) {
    return ChainBuilder.EMPTY.group(name);
  }

  ////////// PauseSupport
  /** A shortcut for {@link PauseType#Disabled} */
  public static PauseType disabledPauses = PauseType.Disabled;

  /** A shortcut for {@link PauseType#Constant} */
  public static PauseType constantPauses = PauseType.Constant;

  /** A shortcut for {@link PauseType#Exponential} */
  public static PauseType exponentialPauses = PauseType.Exponential;

  /** A shortcut for {@link PauseType.NormalWithStdDevDuration} */
  public static @NonNull PauseType normalPausesWithStdDevDuration(@NonNull Duration stdDev) {
    return new PauseType.NormalWithStdDevDuration(stdDev);
  }

  /** A shortcut for {@link PauseType.NormalWithPercentageDuration} */
  public static @NonNull PauseType normalPausesWithPercentageDuration(double stdDev) {
    return new PauseType.NormalWithPercentageDuration(stdDev);
  }

  /** A shortcut for {@link PauseType.Custom} */
  public static @NonNull PauseType customPauses(@NonNull Function<Session, Long> f) {
    return new PauseType.Custom(f);
  }

  /** A shortcut for {@link PauseType.UniformPercentage} */
  public static @NonNull PauseType uniformPausesPlusOrMinusPercentage(double plusOrMinus) {
    return new PauseType.UniformPercentage(plusOrMinus);
  }

  /** A shortcut for {@link PauseType.UniformDuration} */
  public static @NonNull PauseType uniformPausesPlusOrMinusDuration(@NonNull Duration plusOrMinus) {
    return new PauseType.UniformDuration(plusOrMinus);
  }

  ////////// CheckSupport
  // Couldn't manage to implement free checkIf
  /**
   * Bootstrap a new bodyString check that extracts the full response message body as a String.
   * Encoding is either the one provided in the message (eg Content-Type charset attribute in HTTP),
   * or the one defined in gatling.conf.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull Find<String> bodyString() {
    return new CheckBuilder.Find.Default<>(
        io.gatling.core.Predef.bodyString(), CoreCheckType.BodyString, String.class, null);
  }

  /**
   * Bootstrap a new bodyBytes check that extracts the full response message body as a byte array.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull Find<byte[]> bodyBytes() {
    return new CheckBuilder.Find.Default<>(
        io.gatling.core.Predef.bodyBytes(), CoreCheckType.BodyBytes, byte[].class, null);
  }

  /**
   * Bootstrap a new bodyLength check that extracts the full response message body's binary length.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull Find<Integer> bodyLength() {
    return CoreCheckBuilders.bodyLength();
  }

  /**
   * Bootstrap a new bodyStream check that extracts the full response message body as an {@link
   * InputStream}.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull Find<InputStream> bodyStream() {
    return new CheckBuilder.Find.Default<>(
        io.gatling.core.Predef.bodyStream(), CoreCheckType.BodyStream, InputStream.class, null);
  }

  /**
   * Bootstrap a new substring check that extracts the indexes of the occurrences of a pattern in
   * the response's body String. Encoding is either the one provided in the message (eg Content-Type
   * charset attribute in HTTP), or the one defined in gatling.conf.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param pattern the searched pattern, expressed as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull MultipleFind<Integer> substring(@NonNull String pattern) {
    return CoreCheckBuilders.substring(pattern);
  }

  /**
   * Bootstrap a new substring check that extracts the indexes of the occurrences of a pattern in
   * the response's body String. Encoding is either the one provided in the message (eg Content-Type
   * charset attribute in HTTP), or the one defined in gatling.conf.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param pattern the searched pattern, expressed as a function
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull MultipleFind<Integer> substring(
      @NonNull Function<Session, String> pattern) {
    return CoreCheckBuilders.substring(pattern);
  }

  /**
   * Bootstrap a new xpath check that extracts nodes with a <a
   * href="https://en.wikipedia.org/wiki/XPath">XPath</a> from response's body <a
   * href="https://en.wikipedia.org/wiki/XML">XML</a> document. Encoding is either the one provided
   * in the message (eg Content-Type charset attribute in HTTP), or the one defined in gatling.conf.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param path the searched path, expressed as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull MultipleFind<String> xpath(@NonNull String path) {
    return new CheckBuilder.MultipleFind.Default<>(
        io.gatling.core.Predef.xpath(
            toStringExpression(path), io.gatling.core.Predef.defaultXmlParsers()),
        CoreCheckType.XPath,
        String.class,
        null);
  }

  /**
   * Bootstrap a new xpath check that extracts nodes with a <a
   * href="https://en.wikipedia.org/wiki/XPath">XPath</a> from response's body <a
   * href="https://en.wikipedia.org/wiki/XML">XML</a> document. Encoding is either the one provided
   * in the message (eg Content-Type charset attribute in HTTP), or the one defined in gatling.conf.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param path the searched path, expressed as a function
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull MultipleFind<String> xpath(
      @NonNull Function<Session, String> path) {
    return new CheckBuilder.MultipleFind.Default<>(
        io.gatling.core.Predef.xpath(
            javaFunctionToExpression(path), io.gatling.core.Predef.defaultXmlParsers()),
        CoreCheckType.XPath,
        String.class,
        null);
  }

  /**
   * Bootstrap a new xpath check that extracts nodes with a <a
   * href="https://en.wikipedia.org/wiki/XPath">XPath</a> from response's body <a
   * href="https://en.wikipedia.org/wiki/XML">XML</a> document. Encoding is either the one provided
   * in the message (eg Content-Type charset attribute in HTTP), or the one defined in gatling.conf.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param path the searched path, expressed as a Gatling Expression Language String
   * @param namespaces the XML <a href="https://en.wikipedia.org/wiki/XML_namespace">namespaces</a>
   *     used in the document
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull MultipleFind<String> xpath(
      @NonNull String path, @NonNull Map<String, String> namespaces) {
    return new CheckBuilder.MultipleFind.Default<>(
        io.gatling.core.Predef.xpath(
            toStringExpression(path),
            toScalaMap(namespaces),
            io.gatling.core.Predef.defaultXmlParsers()),
        CoreCheckType.XPath,
        String.class,
        null);
  }

  /**
   * Bootstrap a new xpath check that extracts nodes with a <a
   * href="https://en.wikipedia.org/wiki/XPath">XPath</a> from response's body <a
   * href="https://en.wikipedia.org/wiki/XML">XML</a> document. Encoding is either the one provided
   * in the message (eg Content-Type charset attribute in HTTP), or the one defined in gatling.conf.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param path the searched path, expressed as a function
   * @param namespaces the XML <a href="https://en.wikipedia.org/wiki/XML_namespace">namespaces</a>
   *     used in the document
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull MultipleFind<String> xpath(
      @NonNull Function<Session, String> path, @NonNull Map<String, String> namespaces) {
    return new CheckBuilder.MultipleFind.Default<>(
        io.gatling.core.Predef.xpath(
            javaFunctionToExpression(path),
            toScalaMap(namespaces),
            io.gatling.core.Predef.defaultXmlParsers()),
        CoreCheckType.XPath,
        String.class,
        null);
  }

  /**
   * Bootstrap a new css check that extracts nodes with a <a
   * href="https://developer.mozilla.org/en-US/docs/Web/CSS/CSS_Selectors">CSS Selector</a> from
   * response's body HTML document. Encoding is either the one provided in the message (eg
   * Content-Type charset attribute in HTTP), or the one defined in gatling.conf.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param selector the searched selector, expressed as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull CssOfTypeMultipleFind css(@NonNull String selector) {
    return new CheckBuilder.Css(
        io.gatling.core.Predef.css(
            toStringExpression(selector), io.gatling.core.Predef.defaultCssSelectors()));
  }

  /**
   * Bootstrap a new css check that extracts nodes with a <a
   * href="https://developer.mozilla.org/en-US/docs/Web/CSS/CSS_Selectors">CSS Selector</a> from
   * response's body HTML document. Encoding is either the one provided in the message (eg
   * Content-Type charset attribute in HTTP), or the one defined in gatling.conf.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param selector the searched selector, expressed as a function
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull CssOfTypeMultipleFind css(
      @NonNull Function<Session, String> selector) {
    return new CheckBuilder.Css(
        io.gatling.core.Predef.css(
            javaFunctionToExpression(selector), io.gatling.core.Predef.defaultCssSelectors()));
  }

  /**
   * Bootstrap a new css check that extracts nodes with a <a
   * href="https://developer.mozilla.org/en-US/docs/Web/CSS/CSS_Selectors">CSS Selector</a> from
   * response's body HTML document. Encoding is either the one provided in the message (eg
   * Content-Type charset attribute in HTTP), or the one defined in gatling.conf.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param selector the searched selector, expressed as a Gatling Expression Language String
   * @param nodeAttribute the attribute of the selected nodes to capture, if not the node itself
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull CssOfTypeMultipleFind css(
      @NonNull String selector, @NonNull String nodeAttribute) {
    return new CheckBuilder.Css(
        io.gatling.core.Predef.css(
            toStringExpression(selector),
            nodeAttribute,
            io.gatling.core.Predef.defaultCssSelectors()));
  }

  /**
   * Bootstrap a new css check that extracts nodes with a <a
   * href="https://developer.mozilla.org/en-US/docs/Web/CSS/CSS_Selectors">CSS Selector</a> from
   * response's body HTML document. Encoding is either the one provided in the message (eg
   * Content-Type charset attribute in HTTP), or the one defined in gatling.conf.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param selector the searched selector, expressed as a function
   * @param nodeAttribute the attribute of the selected nodes to capture, if not the node itself
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull CssOfTypeMultipleFind css(
      @NonNull Function<Session, String> selector, @NonNull String nodeAttribute) {
    return new CheckBuilder.Css(
        io.gatling.core.Predef.css(
            javaFunctionToExpression(selector),
            nodeAttribute,
            io.gatling.core.Predef.defaultCssSelectors()));
  }

  /**
   * Bootstrap a new form check that extracts an HTML form's input nodes with a <a
   * href="https://developer.mozilla.org/en-US/docs/Web/CSS/CSS_Selectors">CSS Selector</a> from
   * response's body HTML document. Encoding is either the one provided in the message (eg
   * Content-Type charset attribute in HTTP), or the one defined in gatling.conf.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param selector the searched selector, expressed as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull MultipleFind<Map<String, Object>> form(
      @NonNull String selector) {
    return new CheckBuilder.MultipleFind.Default<>(
        io.gatling.core.Predef.form(
            toStringExpression(selector), io.gatling.core.Predef.defaultCssSelectors()),
        CoreCheckType.Css,
        Map.class,
        Converters::toJavaFormMap);
  }

  /**
   * Bootstrap a new form check that extracts an HTML form's input nodes with a <a
   * href="https://developer.mozilla.org/en-US/docs/Web/CSS/CSS_Selectors">CSS Selector</a> from
   * response's body HTML document. Encoding is either the one provided in the message (eg
   * Content-Type charset attribute in HTTP), or the one defined in gatling.conf.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param selector the searched selector, expressed as a function
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull MultipleFind<Map<String, Object>> form(
      @NonNull Function<Session, String> selector) {
    return new CheckBuilder.MultipleFind.Default<>(
        io.gatling.core.Predef.form(
            javaFunctionToExpression(selector), io.gatling.core.Predef.defaultCssSelectors()),
        CoreCheckType.Css,
        Map.class,
        Converters::toJavaFormMap);
  }

  /**
   * Bootstrap a new jsonPath check that extracts nodes with a <a
   * href="https://goessner.net/articles/JsonPath/">JsonPath</a> path from response's body JSON
   * tree.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param path the searched path, expressed as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull JsonOfTypeMultipleFind jsonPath(@NonNull String path) {
    return new CheckBuilder.JsonPath(
        io.gatling.core.Predef.jsonPath(
            toStringExpression(path), io.gatling.core.Predef.defaultJsonPaths()));
  }

  /**
   * Bootstrap a new jsonPath check that extracts nodes with a <a
   * href="https://goessner.net/articles/JsonPath/">JsonPath</a> path from response's body JSON
   * tree.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param path the searched path, expressed as a function
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull JsonOfTypeMultipleFind jsonPath(
      @NonNull Function<Session, String> path) {
    return new CheckBuilder.JsonPath(
        io.gatling.core.Predef.jsonPath(
            javaFunctionToExpression(path), io.gatling.core.Predef.defaultJsonPaths()));
  }

  /**
   * Bootstrap a new jmesPath check that extracts nodes with a <a
   * href="https://jmespath.org/">JMESPath</a> path from response's body JSON tree.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param path the searched path, expressed as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull JsonOfTypeFind jmesPath(@NonNull String path) {
    return new CheckBuilder.JmesPath(
        io.gatling.core.Predef.jmesPath(
            toStringExpression(path), io.gatling.core.Predef.defaultJmesPaths()));
  }

  /**
   * Bootstrap a new jmesPath check that extracts nodes with a <a
   * href="https://jmespath.org/">JMESPath</a> path from response's body JSON tree.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param path the searched path, expressed as a function
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull JsonOfTypeFind jmesPath(
      @NonNull Function<Session, String> path) {
    return new CheckBuilder.JmesPath(
        io.gatling.core.Predef.jmesPath(
            javaFunctionToExpression(path), io.gatling.core.Predef.defaultJmesPaths()));
  }

  /**
   * Bootstrap a new jsonpJsonPath check that extracts nodes with a <a
   * href="https://goessner.net/articles/JsonPath/">JsonPath</a> path from response's body <a
   * href="https://en.wikipedia.org/wiki/JSONP">JSONP</a> payload.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param path the searched path, expressed as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull JsonOfTypeMultipleFind jsonpJsonPath(@NonNull String path) {
    return new CheckBuilder.JsonpJsonPath(
        io.gatling.core.Predef.jsonpJsonPath(
            toStringExpression(path), io.gatling.core.Predef.defaultJsonPaths()));
  }

  /**
   * Bootstrap a new jsonpJsonPath check that extracts nodes with a <a
   * href="https://goessner.net/articles/JsonPath/">JsonPath</a> path from response's body <a
   * href="https://en.wikipedia.org/wiki/JSONP">JSONP</a> payload.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param path the searched path, expressed as a function
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull JsonOfTypeMultipleFind jsonpJsonPath(
      @NonNull Function<Session, String> path) {
    return new CheckBuilder.JsonpJsonPath(
        io.gatling.core.Predef.jsonpJsonPath(
            javaFunctionToExpression(path), io.gatling.core.Predef.defaultJsonPaths()));
  }

  /**
   * Bootstrap a new jsonpJmesPath check that extracts nodes with a <a
   * href="https://jmespath.org/">JMESPath</a> path from response's body JSON <a
   * href="https://en.wikipedia.org/wiki/JSONP">JSONP</a> payload.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param path the searched path, expressed as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull JsonOfTypeFind jsonpJmesPath(@NonNull String path) {
    return new CheckBuilder.JsonpJmesPath(
        io.gatling.core.Predef.jsonpJmesPath(
            toStringExpression(path), io.gatling.core.Predef.defaultJmesPaths()));
  }

  /**
   * Bootstrap a new jsonpJmesPath check that extracts nodes with a <a
   * href="https://jmespath.org/">JMESPath</a> path from response's body JSON <a
   * href="https://en.wikipedia.org/wiki/JSONP">JSONP</a> payload.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param path the searched path, expressed as a function
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull JsonOfTypeFind jsonpJmesPath(
      @NonNull Function<Session, String> path) {
    return new CheckBuilder.JsonpJmesPath(
        io.gatling.core.Predef.jsonpJmesPath(
            javaFunctionToExpression(path), io.gatling.core.Predef.defaultJmesPaths()));
  }

  /**
   * Bootstrap a new regex check that extracts capture groups with a <a
   * href="https://docs.oracle.com/javase/8/docs/api/java/util/regex/Pattern.html">Java Regular
   * Expression</a> from response's body String. Encoding is either the one provided in the message
   * (eg Content-Type charset attribute in HTTP), or the one defined in gatling.conf.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param pattern the searched pattern, expressed as a Gatling Expression Language String
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull CaptureGroupCheckBuilder regex(@NonNull String pattern) {
    return new CheckBuilder.Regex(
        io.gatling.core.Predef.regex(
            toStringExpression(pattern), io.gatling.core.Predef.defaultPatterns()));
  }

  /**
   * Bootstrap a new regex check that extracts capture groups with a <a
   * href="https://docs.oracle.com/javase/8/docs/api/java/util/regex/Pattern.html">Java Regular
   * Expression</a> from response's body String. Encoding is either the one provided in the message
   * (eg Content-Type charset attribute in HTTP), or the one defined in gatling.conf.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @param pattern the searched pattern, expressed as a function
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull CaptureGroupCheckBuilder regex(
      @NonNull Function<Session, String> pattern) {
    return new CheckBuilder.Regex(
        io.gatling.core.Predef.regex(
            javaFunctionToExpression(pattern), io.gatling.core.Predef.defaultPatterns()));
  }

  /**
   * Register some <a href="https://github.com/gatling/jmespath-java#extensions">custom JMESPath
   * functions</a>
   *
   * @param functions the custom functions to register
   */
  public static void registerJmesPathFunctions(
      io.gatling.jmespath.function.@NonNull Function... functions) {
    io.gatling.core.Predef.registerJmesPathFunctions(toScalaSeq(functions));
  }

  /**
   * Bootstrap a new md5 check that extracts the <a href="https://en.wikipedia.org/wiki/MD5">MD5</a>
   * checksum of the response's body.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull Find<String> md5() {
    return new CheckBuilder.Find.Default<>(
        io.gatling.core.Predef.md5(), CoreCheckType.Md5, String.class, null);
  }

  /**
   * Bootstrap a new sha1 check that extracts the <a
   * href="https://en.wikipedia.org/wiki/SHA-1">SHA-1</a> checksum of the response's body.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull Find<String> sha1() {
    return new CheckBuilder.Find.Default<>(
        io.gatling.core.Predef.sha1(), CoreCheckType.Sha1, String.class, null);
  }

  /**
   * Bootstrap a new responseTimeInMillis check that extracts the response time of the request.
   *
   * <p>Note: On contrary to the Scala DSL, the compiler can't check the availability of this check
   * type for your protocol. If the protocol you're using doesn't support it, you'll get a runtime
   * {@link IllegalArgumentException}
   *
   * @return the next DSL step
   */
  public static CheckBuilder.@NonNull Find<Integer> responseTimeInMillis() {
    return CoreCheckBuilders.responseTimeInMillis();
  }

  ////////// FeederSupport

  /**
   * Bootstrap a new <a href="https://datatracker.ietf.org/doc/html/rfc4180">CSV</a> file based
   * feeder
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or absolute
   * @return a new feeder
   */
  public static FeederBuilder.@NonNull SeparatedValues<String> csv(@NonNull String filePath) {
    return FeederBuilder.Impl.csv(filePath);
  }

  /**
   * Bootstrap a new <a href="https://datatracker.ietf.org/doc/html/rfc4180">CSV</a> file based
   * feeder
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or absolute
   * @param quoteChar the quote char to wrap values containing special characters
   * @return a new feeder
   */
  public static FeederBuilder.@NonNull SeparatedValues<String> csv(
      @NonNull String filePath, char quoteChar) {
    return FeederBuilder.Impl.csv(filePath, quoteChar);
  }

  /**
   * Bootstrap a new <a href="https://datatracker.ietf.org/doc/html/rfc4180">CSV</a> file based
   * feeder, where the separator is a semi-colon
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or absolute
   * @return a new feeder
   */
  public static FeederBuilder.@NonNull SeparatedValues<String> ssv(@NonNull String filePath) {
    return FeederBuilder.Impl.ssv(filePath);
  }

  /**
   * Bootstrap a new <a href="https://datatracker.ietf.org/doc/html/rfc4180">CSV</a> file based
   * feeder, where the separator is a semi-colon
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or absolute
   * @param quoteChar the quote char to wrap values containing special characters
   * @return a new feeder
   */
  public static FeederBuilder.@NonNull SeparatedValues<String> ssv(
      @NonNull String filePath, char quoteChar) {
    return FeederBuilder.Impl.ssv(filePath, quoteChar);
  }

  /**
   * Bootstrap a new <a href="https://datatracker.ietf.org/doc/html/rfc4180">CSV</a> file based
   * feeder, where the separator is a tab
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or absolute
   * @return a new feeder
   */
  public static FeederBuilder.@NonNull SeparatedValues<String> tsv(@NonNull String filePath) {
    return FeederBuilder.Impl.tsv(filePath);
  }

  /**
   * Bootstrap a new <a href="https://datatracker.ietf.org/doc/html/rfc4180">CSV</a> file based
   * feeder, where the separator is a tab
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or absolute
   * @param quoteChar the quote char to wrap values containing special characters
   * @return a new feeder
   */
  public static FeederBuilder.@NonNull SeparatedValues<String> tsv(
      @NonNull String filePath, char quoteChar) {
    return FeederBuilder.Impl.tsv(filePath, quoteChar);
  }

  /**
   * Bootstrap a new <a href="https://datatracker.ietf.org/doc/html/rfc4180">CSV</a> file based
   * feeder, where the separator is provided
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or absolute
   * @param separator the provided separator char
   * @return a new feeder
   */
  public static FeederBuilder.@NonNull SeparatedValues<String> separatedValues(
      @NonNull String filePath, char separator) {
    return FeederBuilder.Impl.separatedValues(filePath, separator);
  }

  /**
   * Bootstrap a new <a href="https://datatracker.ietf.org/doc/html/rfc4180">CSV</a> file based
   * feeder, where the separator is provided
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or absolute
   * @param separator the provided separator char
   * @param quoteChar the quote char to wrap values containing special characters
   * @return a new feeder
   */
  public static FeederBuilder.@NonNull SeparatedValues<String> separatedValues(
      @NonNull String filePath, char separator, char quoteChar) {
    return FeederBuilder.Impl.separatedValues(filePath, separator, quoteChar);
  }

  /**
   * Bootstrap a new JSON file based feeder
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or absolute
   * @return a new feeder
   */
  public static FeederBuilder.@NonNull FileBased<Object> jsonFile(@NonNull String filePath) {
    return FeederBuilder.Impl.jsonFile(filePath);
  }

  /**
   * Bootstrap a new JSONL (JSON lines) file based feeder
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or absolute
   * @return a new feeder
   */
  public static FeederBuilder.@NonNull FileBased<Object> jsonlFile(@NonNull String filePath) {
    return FeederBuilder.Impl.jsonlFile(filePath);
  }

  /**
   * Bootstrap a new JSON API based feeder
   *
   * @param url the url of the API
   * @return a new feeder
   */
  public @NonNull static FeederBuilder<Object> jsonUrl(String url) {
    return FeederBuilder.Impl.jsonUrl(url);
  }

  /**
   * Bootstrap a new in-memory array of Maps based feeder
   *
   * @param data the in-memory data
   * @return a new feeder
   */
  @SuppressWarnings("unchecked")
  public static @NonNull FeederBuilder<Object> arrayFeeder(@NonNull Map<String, Object>[] data) {
    scala.collection.immutable.Map<String, Object>[] scalaArray =
        Arrays.stream(data)
            .map(Converters::toScalaMap)
            .toArray(scala.collection.immutable.Map[]::new);
    return new FeederBuilder.Impl<>(
        io.gatling.core.Predef.array2FeederBuilder(
            scalaArray, io.gatling.core.Predef.configuration()));
  }

  /**
   * Bootstrap a new in-memory List of Maps based feeder
   *
   * @param data the in-memory data
   * @return a new feeder
   */
  public static @NonNull FeederBuilder<Object> listFeeder(@NonNull List<Map<String, Object>> data) {
    scala.collection.immutable.Seq<scala.collection.immutable.Map<String, Object>> seq =
        toScalaSeq(data.stream().map(Converters::toScalaMap).collect(Collectors.toList()));
    return new FeederBuilder.Impl<>(
        io.gatling.core.Predef.seq2FeederBuilder(
            seq.toIndexedSeq(), io.gatling.core.Predef.configuration()));
  }

  //////////  CounterSupport

  /**
   * Bootstrap a builder for an action that stores an incrementing value into the virtual users'
   * Session. Values are shared amongst all the virtual users of this load generator, unless {@link
   * CounterBuilder#perUser()} is used.
   *
   * @param key the name of the Session attribute the value is stored into
   * @return a new CounterBuilder
   */
  public static @NonNull CounterBuilder counter(@NonNull String key) {
    return new CounterBuilder(key);
  }

  //////////  QueueSupport

  /**
   * Bootstrap a factory of actions that exchange values over an in-memory queue, so virtual users
   * can communicate with each other.
   *
   * <p>The queue is owned by the returned instance, so it must be stored in a field that's then
   * used everywhere the queue must be accessed.
   *
   * <p>The queue is local to this load generator: when running a distributed test with Gatling
   * Enterprise, each load generator has its own queue and they don't exchange values with each
   * other.
   *
   * @param name the name of the queue, only used for logging
   * @return a new SharedQueueBuilder
   */
  public static @NonNull SharedQueueBuilder sharedQueue(@NonNull String name) {
    return new SharedQueueBuilder(name);
  }

  //////////  OpenInjectionSupport

  /**
   * Bootstrap a new open workload rampUsers injection profile, see {@link OpenInjectionStep.Ramp}
   *
   * @param users the total number of users to inject
   * @return the next DSL step
   */
  public static OpenInjectionStep.@NonNull Ramp rampUsers(int users) {
    return new OpenInjectionStep.Ramp(users);
  }

  /**
   * Bootstrap a new open workload stress peak injection profile, see {@link
   * OpenInjectionStep.StressPeak}
   *
   * @param users the total number of users to inject
   * @return the next DSL step
   */
  public static OpenInjectionStep.@NonNull StressPeak stressPeakUsers(int users) {
    return new OpenInjectionStep.StressPeak(users);
  }

  /**
   * Bootstrap a new open workload atOnceUsers injection profile, see {@link
   * OpenInjectionStep#atOnceUsers(int)}
   *
   * @param users the total number of users to inject
   * @return the next DSL step
   */
  public static @NonNull OpenInjectionStep atOnceUsers(int users) {
    return OpenInjectionStep.atOnceUsers(users);
  }

  /**
   * Bootstrap a new open workload constantUsersPerSec injection profile, see {@link
   * OpenInjectionStep.ConstantRate}
   *
   * @param rate the users per second rate
   * @return the next DSL step
   */
  public static OpenInjectionStep.@NonNull ConstantRate constantUsersPerSec(double rate) {
    return new OpenInjectionStep.ConstantRate(rate);
  }

  /**
   * Bootstrap a new open workload rampUsersPerSec injection profile, see {@link
   * OpenInjectionStep.RampRate}
   *
   * @param rate the users per second start rate
   * @return the next DSL step
   */
  public static OpenInjectionStep.@NonNull RampRate rampUsersPerSec(double rate) {
    return new OpenInjectionStep.RampRate(rate);
  }

  /**
   * Bootstrap a new open workload nothingFor injection profile, see {@link
   * OpenInjectionStep#nothingFor(Duration)}
   *
   * @param durationSeconds the duration in seconds
   * @return the next DSL step
   */
  public static @NonNull OpenInjectionStep nothingFor(long durationSeconds) {
    return nothingFor(Duration.ofSeconds(durationSeconds));
  }

  /**
   * Bootstrap a new open workload nothingFor injection profile, see {@link
   * OpenInjectionStep#nothingFor(Duration)}
   *
   * @param duration the duration
   * @return the next DSL step
   */
  public static @NonNull OpenInjectionStep nothingFor(@NonNull Duration duration) {
    return OpenInjectionStep.nothingFor(duration);
  }

  /**
   * Bootstrap a new open workload incrementUsersPerSec injection profile, see {@link
   * OpenInjectionStep.Stairs}
   *
   * @param rateIncrement the difference of users per second rate between levels of the stairs
   * @return the next DSL step
   */
  public static OpenInjectionStep.@NonNull Stairs incrementUsersPerSec(double rateIncrement) {
    return new OpenInjectionStep.Stairs(rateIncrement);
  }

  //////////  ClosedInjectionSupport
  /**
   * Bootstrap a new closed workload constantConcurrentUsers injection profile, see {@link
   * ClosedInjectionStep.Constant}
   *
   * @param users the number of concurrent users
   * @return the next DSL step
   */
  public static ClosedInjectionStep.@NonNull Constant constantConcurrentUsers(int users) {
    return new ClosedInjectionStep.Constant(users);
  }

  /**
   * Bootstrap a new closed workload rampConcurrentUsers injection profile, see {@link
   * ClosedInjectionStep.Ramp}
   *
   * @param from the number of concurrent users at the start of the ramp
   * @return the next DSL step
   */
  public static ClosedInjectionStep.@NonNull Ramp rampConcurrentUsers(int from) {
    return new ClosedInjectionStep.Ramp(from);
  }

  /**
   * Bootstrap a new closed workload incrementConcurrentUsers injection profile, see {@link
   * ClosedInjectionStep.Stairs}
   *
   * @param usersIncrement the difference of concurrent users between levels of the stairs
   * @return the next DSL step
   */
  public static ClosedInjectionStep.@NonNull Stairs incrementConcurrentUsers(int usersIncrement) {
    return new ClosedInjectionStep.Stairs(usersIncrement);
  }

  //////////  ThrottlingSupport

  /**
   * Bootstrap a new reachRps throttling profile, see {@link ThrottleStep.ReachIntermediate}
   *
   * @param target the target requests per second
   * @return the next DSL step
   */
  public static ThrottleStep.@NonNull ReachIntermediate reachRps(int target) {
    return new ThrottleStep.ReachIntermediate(target);
  }

  /**
   * Bootstrap a new holdFor throttling profile that limits rps to its current value
   *
   * @param duration the duration of the plateau in seconds
   * @return the next DSL step
   */
  public static @NonNull ThrottleStep holdFor(long duration) {
    return holdFor(Duration.ofSeconds(duration));
  }

  /**
   * Bootstrap a new holdFor throttling profile that limits rps to its current value
   *
   * @param duration the duration of the plateau
   * @return the next DSL step
   */
  public static @NonNull ThrottleStep holdFor(@NonNull Duration duration) {
    return new ThrottleStep(
        new io.gatling.core.controller.throttle.Hold(toScalaDuration(duration)));
  }

  /**
   * Bootstrap a new jumpToRps throttling profile that change the rps limit to a new value
   *
   * @param target the new limit
   * @return the next DSL step
   */
  public static @NonNull ThrottleStep jumpToRps(int target) {
    return new ThrottleStep(new io.gatling.core.controller.throttle.Jump(target));
  }

  //////////  SloSupport

  /** Bootstrap a service level objective, for example {@code slo.requests().errorRatio().lt(1)} */
  public static final Slo.Scopes slo = Slo.Scopes.INSTANCE;

  //////////  AssertionSupport

  /**
   * Bootstrap a new global assertion that targets stats aggregated on all requests
   *
   * @return the next DSL step
   * @deprecated since 3.17.0, use {@link Simulation.SetUp#slos(Slo...)} with {@link
   *     Slo.Scopes#requests()} instead
   */
  @Deprecated
  public static Assertion.@NonNull WithPath global() {
    return new Assertion.WithPath(AssertionPath.Global$.MODULE$);
  }

  /**
   * Bootstrap a new forAll assertion that targets stats on each individual request type
   *
   * @return the next DSL step
   * @deprecated since 3.17.0, use {@link Simulation.SetUp#slos(Slo...)} with {@link
   *     Slo.Scopes#forEachRequest()} instead
   */
  @Deprecated
  public static Assertion.@NonNull WithPath forAll() {
    return new Assertion.WithPath(AssertionPath.ForAll$.MODULE$);
  }

  /**
   * Bootstrap a new details assertion that targets stats on a specific request type
   *
   * @return the next DSL step
   * @deprecated since 3.17.0, use {@link Simulation.SetUp#slos(Slo...)} with {@link
   *     Slo.Scopes#request(String, String...)} or {@link Slo.Scopes#group(String, String...)}
   *     instead
   */
  @Deprecated
  public static Assertion.@NonNull WithPath details(@NonNull String... parts) {
    Seq<String> stringSeq = toScalaSeq(parts);
    return new Assertion.WithPath(new AssertionPath.Details(stringSeq.toList()));
  }

  ////////// BodySupport
  /**
   * A function to pass to process the request body and compress it with GZIP before writing it on
   * the wire
   */
  public static final Function<Body, Body.WithBytes> gzipBody =
      javaBody ->
          new Body.WithBytes(io.gatling.core.body.BodyProcessors.gzip().apply(javaBody.asScala()));

  /**
   * Create a body from a String.
   *
   * <p>Can also be used as a {@code Function<Session, String>} to define the expected value in a
   * check.
   *
   * @param string the body expressed as a gatling Expression Language String
   * @return a body
   */
  public static Body.@NonNull WithString StringBody(@NonNull String string) {
    return new Body.WithString(
        io.gatling.core.Predef.StringBody(string, io.gatling.core.Predef.configuration()));
  }

  /**
   * Create a body from a String.
   *
   * <p>Can also be used as a {@code Function<Session, String>} to define the expected value in a
   * check.
   *
   * @param f the body expressed as a function
   * @return a body
   */
  public static Body.@NonNull WithString StringBody(@NonNull Function<Session, String> f) {
    return new Body.WithString(
        io.gatling.core.Predef.StringBody(
            javaFunctionToExpression(f), io.gatling.core.Predef.configuration()));
  }

  /**
   * Create a body from a file. Bytes will be sent without any transformation.
   *
   * <p>Can also be used as a {@code Function<Session, byte[]>} to define the expected value in a
   * check.
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or
   *     absolute, expressed as a Gatling Expression Language String
   * @return a body
   */
  public static Body.@NonNull WithBytes RawFileBody(@NonNull String filePath) {
    return new Body.WithBytes(
        io.gatling.core.Predef.RawFileBody(
            toStringExpression(filePath), io.gatling.core.Predef.rawFileBodies()));
  }

  /**
   * Create a body from a file. Bytes will be sent without any transformation.
   *
   * <p>Can also be used as a {@code Function<Session, byte[]>} to define the expected value in a
   * check.
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or
   *     absolute, expressed as a function
   * @return a body
   */
  public static Body.@NonNull WithBytes RawFileBody(@NonNull Function<Session, String> filePath) {
    return new Body.WithBytes(
        io.gatling.core.Predef.RawFileBody(
            javaFunctionToExpression(filePath), io.gatling.core.Predef.rawFileBodies()));
  }

  /**
   * Create a body from a file. File text content will be processed as a Gatling Expression Language
   * String.
   *
   * <p>Can also be used as a {@code Function<Session, String>} to define the expected value in a
   * check.
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or
   *     absolute, expressed as a Gatling Expression Language String
   * @return a body
   */
  public static Body.@NonNull WithString ElFileBody(@NonNull String filePath) {
    return new Body.WithString(
        io.gatling.core.Predef.ElFileBody(
            toStringExpression(filePath), io.gatling.core.Predef.elFileBodies()));
  }

  /**
   * Create a body from a file. File text content will be processed as a Gatling Expression Language
   * String.
   *
   * <p>Can also be used as a {@code Function<Session, String>} to define the expected value in a
   * check.
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or
   *     absolute, expressed as a function
   * @return a body
   */
  public static Body.@NonNull WithString ElFileBody(@NonNull Function<Session, String> filePath) {
    return new Body.WithString(
        io.gatling.core.Predef.ElFileBody(
            javaFunctionToExpression(filePath), io.gatling.core.Predef.elFileBodies()));
  }

  /**
   * Create a body from String processed as a <a href="https://pebbletemplates.io/">Pebble
   * template</a>.
   *
   * <p>Can also be used as a {@code Function<Session, String>} to define the expected value in a
   * check.
   *
   * @param string the Pebble string
   * @return a body
   */
  public static Body.@NonNull WithString PebbleStringBody(@NonNull String string) {
    return new Body.WithString(
        io.gatling.core.Predef.PebbleStringBody(string, io.gatling.core.Predef.configuration()));
  }

  /**
   * Create a body from a file. File text content will be processed as a <a
   * href="https://pebbletemplates.io/">Pebble template</a>.
   *
   * <p>Can also be used as a {@code Function<Session, String>} to define the expected value in a
   * check.
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or
   *     absolute, expressed as a Gatling Expression Language String
   * @return a body
   */
  public static Body.@NonNull WithString PebbleFileBody(@NonNull String filePath) {
    return new Body.WithString(
        io.gatling.core.Predef.PebbleFileBody(
            toStringExpression(filePath),
            io.gatling.core.Predef.pebbleFileBodies(),
            io.gatling.core.Predef.configuration()));
  }

  /**
   * Create a body from a file. File text content will be processed as a <a
   * href="https://pebbletemplates.io/">Pebble template</a>.
   *
   * <p>Can also be used as a {@code Function<Session, String>} to define the expected value in a
   * check.
   *
   * @param filePath the path of the file, either relative to the root of the classpath, or
   *     absolute, expressed as a function
   * @return a body
   */
  public static Body.@NonNull WithString PebbleFileBody(
      @NonNull Function<Session, String> filePath) {
    return new Body.WithString(
        io.gatling.core.Predef.PebbleFileBody(
            javaFunctionToExpression(filePath),
            io.gatling.core.Predef.pebbleFileBodies(),
            io.gatling.core.Predef.configuration()));
  }

  /**
   * Create a body from a byte array. Bytes will be sent as is.
   *
   * <p>Can also be used as a {@code Function<Session, byte[]>} to define the expected value in a
   * check.
   *
   * @param bytes the bytes
   * @return a body
   */
  public static Body.@NonNull WithBytes ByteArrayBody(byte[] bytes) {
    return new Body.WithBytes(io.gatling.core.Predef.ByteArrayBody(toStaticValueExpression(bytes)));
  }

  /**
   * Create a body from a byte array. Bytes will be sent as is.
   *
   * <p>Can also be used as a {@code Function<Session, byte[]>} to define the expected value in a
   * check.
   *
   * @param bytes the bytes, expressed as a Gatling Expression Language String
   * @return a body
   */
  public static Body.@NonNull WithBytes ByteArrayBody(@NonNull String bytes) {
    return new Body.WithBytes(io.gatling.core.Predef.ByteArrayBody(toBytesExpression(bytes)));
  }

  /**
   * Create a body from a byte array. Bytes will be sent as is.
   *
   * <p>Can also be used as a {@code Function<Session, byte[]>} to define the expected value in a
   * check.
   *
   * @param bytes the bytes, expressed as a function
   * @return a body
   */
  public static Body.@NonNull WithBytes ByteArrayBody(@NonNull Function<Session, byte[]> bytes) {
    return new Body.WithBytes(
        io.gatling.core.Predef.ByteArrayBody(javaFunctionToExpression(bytes)));
  }

  /**
   * Create a body from a byte stream. Bytes will be sent as is.
   *
   * @param stream the bytes, expressed as a function
   * @return a body
   */
  public static @NonNull Body InputStreamBody(@NonNull Function<Session, InputStream> stream) {
    return new Body.Default(
        io.gatling.core.Predef.InputStreamBody(javaFunctionToExpression(stream)));
  }

  /**
   * Register some <a href="https://pebbletemplates.io/wiki/guide/extending-pebble/">custom Pebble
   * extensions</a>
   *
   * @param extensions the custom extensions
   */
  public static void registerPebbleExtensions(@NonNull Extension... extensions) {
    io.gatling.core.Predef.registerPebbleExtensions(toScalaSeq(extensions));
  }

  /**
   * A Choice for a doSwitch block
   *
   * @param key the key to match
   * @return the next component to define the chain to be executed on match
   */
  public static Choice.WithKey.Then onCase(@NonNull Object key) {
    return new Choice.WithKey.Then(key);
  }

  /**
   * A Choice for a randomSwitch block
   *
   * @param percent the weight of this branch
   * @return the next component to define the chain to be executed on match
   */
  public static Choice.WithWeight.Then percent(double percent) {
    return new Choice.WithWeight.Then(percent);
  }

  /**
   * Bootstrap a builder for performing a dummy action that emulates a network remote call
   *
   * @param actionName the name of the action, as a Gatling EL String
   * @param responseTime the response time of the action
   * @return a DummyBuilder
   */
  public static DummyBuilder dummy(@NonNull String actionName, int responseTime) {
    return new DummyBuilder(
        Expressions.toStringExpression(actionName),
        Expressions.toStaticValueExpression(responseTime));
  }

  /**
   * Bootstrap a builder for performing a dummy action that emulates a network remote call
   *
   * @param actionName the name of the action, as a Gatling EL String
   * @param responseTime the response time of the action, as a Gatling EL String
   * @return a DummyBuilder
   */
  public static DummyBuilder dummy(@NonNull String actionName, @NonNull String responseTime) {
    return new DummyBuilder(
        Expressions.toStringExpression(actionName), Expressions.toIntExpression(responseTime));
  }

  /**
   * Bootstrap a builder for performing a dummy action that emulates a network remote call
   *
   * @param actionName the name of the action, as a Gatling EL String
   * @param responseTime the response time of the action, as a function
   * @return a DummyBuilder
   */
  public static DummyBuilder dummy(
      @NonNull String actionName, @NonNull Function<Session, Integer> responseTime) {
    return new DummyBuilder(
        Expressions.toStringExpression(actionName),
        Expressions.javaIntegerFunctionToExpression(responseTime));
  }

  /**
   * Bootstrap a builder for performing a dummy action that emulates a network remote call
   *
   * @param actionName the name of the action, as a function
   * @param responseTime the response time of the action
   * @return a DummyBuilder
   */
  public static DummyBuilder dummy(
      @NonNull Function<Session, String> actionName, int responseTime) {
    return new DummyBuilder(
        Expressions.javaFunctionToExpression(actionName),
        Expressions.toStaticValueExpression(responseTime));
  }

  /**
   * Bootstrap a builder for performing a dummy action that emulates a network remote call
   *
   * @param actionName the name of the action, as a Gatling EL String
   * @param responseTime the response time of the action, as function
   * @return a DummyBuilder
   */
  public static DummyBuilder dummy(
      @NonNull Function<Session, String> actionName, @NonNull String responseTime) {
    return new DummyBuilder(
        Expressions.javaFunctionToExpression(actionName),
        Expressions.toIntExpression(responseTime));
  }

  /**
   * Bootstrap a builder for performing a dummy action that emulates a network remote call
   *
   * @param actionName the name of the action, as a function
   * @param responseTime the response time of the action, as a function
   * @return a DummyBuilder
   */
  public static DummyBuilder dummy(
      @NonNull Function<Session, String> actionName,
      @NonNull Function<Session, Integer> responseTime) {
    return new DummyBuilder(
        Expressions.javaFunctionToExpression(actionName),
        Expressions.javaIntegerFunctionToExpression(responseTime));
  }
}
