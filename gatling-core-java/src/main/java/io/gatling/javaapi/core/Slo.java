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

import static io.gatling.javaapi.core.internal.Converters.toScalaSeq;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;

/**
 * A service level objective, built from one of the scopes of {@link CoreDsl#slo}, for example
 * {@code slo.requests().errorRatio().lt(1)}.
 *
 * <p>By default, an SLO applies to the whole run and fails the run when it is not met.
 *
 * <p>Immutable, so all methods return a new occurrence and leave the original unmodified.
 */
public final class Slo {

  private final io.gatling.core.slo.Slo wrapped;

  Slo(io.gatling.core.slo.Slo wrapped) {
    this.wrapped = wrapped;
  }

  /**
   * For internal use only
   *
   * @return the wrapped Scala instance
   */
  public io.gatling.core.slo.Slo asScala() {
    return wrapped;
  }

  /**
   * Check the SLO on each minute of the run, not on the whole run. Each minute with samples must
   * meet the condition. Gatling Enterprise only.
   *
   * @return a new Slo
   */
  public @NonNull Slo inEveryMinute() {
    return new Slo(wrapped.inEveryMinute());
  }

  /**
   * Check the SLO on each minute of the run, not on the whole run. This percentage of the minutes
   * with samples must meet the condition. Gatling Enterprise only.
   *
   * @param percent the percentage of the minutes, in ]0, 100]
   * @return a new Slo
   */
  public @NonNull Slo inPercentOfMinutes(double percent) {
    return new Slo(wrapped.inPercentOfMinutes(percent));
  }

  @Override
  public String toString() {
    return wrapped.toString();
  }

  private static scala.collection.immutable.Seq<String> tail(String... pathParts) {
    return toScalaSeq(Arrays.asList(pathParts));
  }

  /** The scopes an SLO starts from, as {@link CoreDsl#slo}. */
  public static final class Scopes {

    static final Scopes INSTANCE = new Scopes();

    private Scopes() {}

    /**
     * All the requests of the run, as one.
     *
     * @return the next step of the DSL
     */
    public @NonNull RequestScope requests() {
      return new RequestScope(io.gatling.core.slo.Slo.Scopes$.MODULE$.requests());
    }

    /**
     * Each request of the run, one by one.
     *
     * @return the next step of the DSL
     */
    public @NonNull RequestScope forEachRequest() {
      return new RequestScope(io.gatling.core.slo.Slo.Scopes$.MODULE$.forEachRequest());
    }

    /**
     * One request, by its groups then its name, for example {@code slo.request("Checkout",
     * "Login")}.
     *
     * @param path the first part of the path
     * @param pathParts the next parts of the path, the last one being the request name
     * @return the next step of the DSL
     */
    public @NonNull RequestScope request(@NonNull String path, @NonNull String... pathParts) {
      return new RequestScope(
          io.gatling.core.slo.Slo.Scopes$.MODULE$.request(path, tail(pathParts)));
    }

    /**
     * One group, by its path from the root group, for example {@code slo.group("Checkout",
     * "Payment")}.
     *
     * @param path the root group
     * @param pathParts the nested groups
     * @return the next step of the DSL
     */
    public @NonNull GroupScope group(@NonNull String path, @NonNull String... pathParts) {
      return new GroupScope(io.gatling.core.slo.Slo.Scopes$.MODULE$.group(path, tail(pathParts)));
    }

    /**
     * Each group of the run, one by one.
     *
     * @return the next step of the DSL
     */
    public @NonNull GroupScope forEachGroup() {
      return new GroupScope(io.gatling.core.slo.Slo.Scopes$.MODULE$.forEachGroup());
    }

    /**
     * The steps of the browser users, as one. Narrow it with {@code named} and {@code inGroup}.
     * Gatling Enterprise only.
     *
     * @return the next step of the DSL
     */
    public @NonNull BrowserStepScope browserSteps() {
      return new BrowserStepScope(io.gatling.core.slo.Slo.Scopes$.MODULE$.browserSteps());
    }

    /**
     * The Web Vitals of the pages that the browser users load, as one. Narrow it with {@code named}
     * and {@code inGroup}. Gatling Enterprise only.
     *
     * @return the next step of the DSL
     */
    public @NonNull BrowserWebVitalScope browserWebVitals() {
      return new BrowserWebVitalScope(io.gatling.core.slo.Slo.Scopes$.MODULE$.browserWebVitals());
    }

    /**
     * The API calls of the pages that the browser users load, as one. Narrow it with {@code named},
     * {@code endpoint} and {@code inGroup}. Gatling Enterprise only.
     *
     * @return the next step of the DSL
     */
    public @NonNull BrowserApiCallScope browserApiCalls() {
      return new BrowserApiCallScope(io.gatling.core.slo.Slo.Scopes$.MODULE$.browserApiCalls());
    }
  }

  /** The measures of request scopes. */
  public static final class RequestScope {
    private final io.gatling.core.slo.Slo.RequestScope wrapped;

    RequestScope(io.gatling.core.slo.Slo.RequestScope wrapped) {
      this.wrapped = wrapped;
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull StatStep responseTime() {
      return new StatStep(wrapped.responseTime());
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep count() {
      return new ConditionStep(wrapped.count());
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep successCount() {
      return new ConditionStep(wrapped.successCount());
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep errorCount() {
      return new ConditionStep(wrapped.errorCount());
    }

    /**
     * @return the next step of the DSL, in percent
     */
    public @NonNull ConditionStep successRatio() {
      return new ConditionStep(wrapped.successRatio());
    }

    /**
     * @return the next step of the DSL, in percent
     */
    public @NonNull ConditionStep errorRatio() {
      return new ConditionStep(wrapped.errorRatio());
    }

    /**
     * @return the next step of the DSL, in requests per second
     */
    public @NonNull ConditionStep throughput() {
      return new ConditionStep(wrapped.throughput());
    }
  }

  /** The measures of group scopes. */
  public static final class GroupScope {
    private final io.gatling.core.slo.Slo.GroupScope wrapped;

    GroupScope(io.gatling.core.slo.Slo.GroupScope wrapped) {
      this.wrapped = wrapped;
    }

    /**
     * From the start to the end of the group, pauses included. Gatling Enterprise only.
     *
     * @return the next step of the DSL
     */
    public @NonNull StatStep duration() {
      return new StatStep(wrapped.duration());
    }

    /**
     * The time spent in the requests of the group, pauses excluded.
     *
     * @return the next step of the DSL
     */
    public @NonNull StatStep activeTime() {
      return new StatStep(wrapped.activeTime());
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep count() {
      return new ConditionStep(wrapped.count());
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep successCount() {
      return new ConditionStep(wrapped.successCount());
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep errorCount() {
      return new ConditionStep(wrapped.errorCount());
    }

    /**
     * @return the next step of the DSL, in percent
     */
    public @NonNull ConditionStep successRatio() {
      return new ConditionStep(wrapped.successRatio());
    }

    /**
     * @return the next step of the DSL, in percent
     */
    public @NonNull ConditionStep errorRatio() {
      return new ConditionStep(wrapped.errorRatio());
    }

    /**
     * @return the next step of the DSL, in groups per second
     */
    public @NonNull ConditionStep throughput() {
      return new ConditionStep(wrapped.throughput());
    }
  }

  /** The measures of the browser steps. Gatling Enterprise only. */
  public static final class BrowserStepScope {
    private final io.gatling.core.slo.Slo.BrowserStepScope wrapped;

    BrowserStepScope(io.gatling.core.slo.Slo.BrowserStepScope wrapped) {
      this.wrapped = wrapped;
    }

    /**
     * Only the steps with this name.
     *
     * @param name the name of the step
     * @return a narrower scope
     */
    public @NonNull BrowserStepScope named(@NonNull String name) {
      return new BrowserStepScope(wrapped.named(name));
    }

    /**
     * Only the steps in this group.
     *
     * @param path the root group
     * @param pathParts the nested groups
     * @return a narrower scope
     */
    public @NonNull BrowserStepScope inGroup(@NonNull String path, @NonNull String... pathParts) {
      return new BrowserStepScope(wrapped.inGroup(path, tail(pathParts)));
    }

    /**
     * From the start to the end of the step.
     *
     * @return the next step of the DSL
     */
    public @NonNull StatStep duration() {
      return new StatStep(wrapped.duration());
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep count() {
      return new ConditionStep(wrapped.count());
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep successCount() {
      return new ConditionStep(wrapped.successCount());
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep errorCount() {
      return new ConditionStep(wrapped.errorCount());
    }

    /**
     * @return the next step of the DSL, in percent
     */
    public @NonNull ConditionStep successRatio() {
      return new ConditionStep(wrapped.successRatio());
    }

    /**
     * @return the next step of the DSL, in percent
     */
    public @NonNull ConditionStep errorRatio() {
      return new ConditionStep(wrapped.errorRatio());
    }

    /**
     * @return the next step of the DSL, in steps per second
     */
    public @NonNull ConditionStep throughput() {
      return new ConditionStep(wrapped.throughput());
    }
  }

  /** The Web Vitals of the pages that the browser users load. Gatling Enterprise only. */
  public static final class BrowserWebVitalScope {
    private final io.gatling.core.slo.Slo.BrowserWebVitalScope wrapped;

    BrowserWebVitalScope(io.gatling.core.slo.Slo.BrowserWebVitalScope wrapped) {
      this.wrapped = wrapped;
    }

    /**
     * Only the pages that the steps with this name load.
     *
     * @param name the name of the step
     * @return a narrower scope
     */
    public @NonNull BrowserWebVitalScope named(@NonNull String name) {
      return new BrowserWebVitalScope(wrapped.named(name));
    }

    /**
     * Only the pages that the steps in this group load.
     *
     * @param path the root group
     * @param pathParts the nested groups
     * @return a narrower scope
     */
    public @NonNull BrowserWebVitalScope inGroup(
        @NonNull String path, @NonNull String... pathParts) {
      return new BrowserWebVitalScope(wrapped.inGroup(path, tail(pathParts)));
    }

    /**
     * Largest Contentful Paint.
     *
     * @return the next step of the DSL, in milliseconds
     */
    public @NonNull StatStep lcp() {
      return new StatStep(wrapped.lcp());
    }

    /**
     * Interaction to Next Paint.
     *
     * @return the next step of the DSL, in milliseconds
     */
    public @NonNull StatStep inp() {
      return new StatStep(wrapped.inp());
    }

    /**
     * Cumulative Layout Shift. On the whole run only.
     *
     * @return the next step of the DSL, without unit
     */
    public @NonNull StatStep cls() {
      return new StatStep(wrapped.cls());
    }

    /**
     * First Contentful Paint.
     *
     * @return the next step of the DSL, in milliseconds
     */
    public @NonNull StatStep fcp() {
      return new StatStep(wrapped.fcp());
    }

    /**
     * Time To First Byte.
     *
     * @return the next step of the DSL, in milliseconds
     */
    public @NonNull StatStep ttfb() {
      return new StatStep(wrapped.ttfb());
    }
  }

  /** The measures of the API calls of the browser pages. Gatling Enterprise only. */
  public static final class BrowserApiCallScope {
    private final io.gatling.core.slo.Slo.BrowserApiCallScope wrapped;

    BrowserApiCallScope(io.gatling.core.slo.Slo.BrowserApiCallScope wrapped) {
      this.wrapped = wrapped;
    }

    /**
     * Only the API calls of the steps with this name.
     *
     * @param name the name of the step
     * @return a narrower scope
     */
    public @NonNull BrowserApiCallScope named(@NonNull String name) {
      return new BrowserApiCallScope(wrapped.named(name));
    }

    /**
     * Only the API calls to this endpoint.
     *
     * @param endpoint the endpoint, for example {@code POST /api/cart}
     * @return a narrower scope
     */
    public @NonNull BrowserApiCallScope endpoint(@NonNull String endpoint) {
      return new BrowserApiCallScope(wrapped.endpoint(endpoint));
    }

    /**
     * Only the API calls of the steps in this group.
     *
     * @param path the root group
     * @param pathParts the nested groups
     * @return a narrower scope
     */
    public @NonNull BrowserApiCallScope inGroup(
        @NonNull String path, @NonNull String... pathParts) {
      return new BrowserApiCallScope(wrapped.inGroup(path, tail(pathParts)));
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull StatStep responseTime() {
      return new StatStep(wrapped.responseTime());
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep count() {
      return new ConditionStep(wrapped.count());
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep successCount() {
      return new ConditionStep(wrapped.successCount());
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep errorCount() {
      return new ConditionStep(wrapped.errorCount());
    }

    /**
     * @return the next step of the DSL, in percent
     */
    public @NonNull ConditionStep successRatio() {
      return new ConditionStep(wrapped.successRatio());
    }

    /**
     * @return the next step of the DSL, in percent
     */
    public @NonNull ConditionStep errorRatio() {
      return new ConditionStep(wrapped.errorRatio());
    }

    /**
     * @return the next step of the DSL, in calls per second
     */
    public @NonNull ConditionStep throughput() {
      return new ConditionStep(wrapped.throughput());
    }
  }

  /** Picks the statistic of a distribution. */
  public static final class StatStep {
    private final io.gatling.core.slo.Slo.StatStep wrapped;

    StatStep(io.gatling.core.slo.Slo.StatStep wrapped) {
      this.wrapped = wrapped;
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep min() {
      return new ConditionStep(wrapped.min());
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep max() {
      return new ConditionStep(wrapped.max());
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep mean() {
      return new ConditionStep(wrapped.mean());
    }

    /**
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep stdDev() {
      return new ConditionStep(wrapped.stdDev());
    }

    /**
     * @param value the percentile, in [0, 100]
     * @return the next step of the DSL
     */
    public @NonNull ConditionStep percentile(double value) {
      return new ConditionStep(wrapped.percentile(value));
    }
  }

  /** Sets the condition that the measure must meet. */
  public static final class ConditionStep {
    private final io.gatling.core.slo.Slo.ConditionStep wrapped;

    ConditionStep(io.gatling.core.slo.Slo.ConditionStep wrapped) {
      this.wrapped = wrapped;
    }

    /**
     * @param threshold the upper bound, excluded
     * @return a complete Slo
     */
    public @NonNull Slo lt(double threshold) {
      return new Slo(wrapped.lt(threshold));
    }

    /**
     * @param threshold the upper bound, included
     * @return a complete Slo
     */
    public @NonNull Slo lte(double threshold) {
      return new Slo(wrapped.lte(threshold));
    }

    /**
     * @param threshold the lower bound, excluded
     * @return a complete Slo
     */
    public @NonNull Slo gt(double threshold) {
      return new Slo(wrapped.gt(threshold));
    }

    /**
     * @param threshold the lower bound, included
     * @return a complete Slo
     */
    public @NonNull Slo gte(double threshold) {
      return new Slo(wrapped.gte(threshold));
    }

    /**
     * @param value the expected value
     * @return a complete Slo
     */
    public @NonNull Slo is(double value) {
      return new Slo(wrapped.is(value));
    }

    /**
     * Alias for {@link ConditionStep#is(double)} as `is` is a reserved keyword in Kotlin
     *
     * @param value the expected value
     * @return a complete Slo
     */
    public @NonNull Slo shouldBe(double value) {
      return is(value);
    }

    /**
     * @param min the lower bound, included
     * @param max the upper bound, included
     * @return a complete Slo
     */
    public @NonNull Slo between(double min, double max) {
      return new Slo(wrapped.between(min, max));
    }

    /**
     * @param min the lower bound
     * @param max the upper bound
     * @param inclusive whether the bounds are included
     * @return a complete Slo
     */
    public @NonNull Slo between(double min, double max, boolean inclusive) {
      return new Slo(wrapped.between(min, max, inclusive));
    }

    /**
     * @param values the expected values
     * @return a complete Slo
     */
    public @NonNull Slo in(double... values) {
      List<Object> boxed = Arrays.stream(values).boxed().collect(Collectors.toList());
      return new Slo(wrapped.in(toScalaSeq(boxed)));
    }

    /**
     * Alias for {@link ConditionStep#in(double...)} as `in` is a reserved keyword in Kotlin
     *
     * @param values the expected values
     * @return a complete Slo
     */
    public @NonNull Slo within(double... values) {
      return in(values);
    }
  }
}
