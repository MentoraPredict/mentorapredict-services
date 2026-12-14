package ec.edu.mentora.platform.trace;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.context.Context;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Carries a trace across an outbox: the {@code traceparent} of the request is saved with the event,
 * and the relay, which runs later in another thread, publishes it as part of that trace. Without
 * the OpenTelemetry agent there is no trace and nothing is saved.
 */
public final class TraceParent {

  private static final Pattern FORMAT =
      Pattern.compile("00-([0-9a-f]{32})-([0-9a-f]{16})-([0-9a-f]{2})");

  private TraceParent() {}

  /** The {@code traceparent} of the current trace, if there is one. */
  public static Optional<String> current() {
    SpanContext span = Span.current().getSpanContext();
    if (!span.isValid()) {
      return Optional.empty();
    }
    return Optional.of(
        "00-" + span.getTraceId() + "-" + span.getSpanId() + "-" + span.getTraceFlags().asHex());
  }

  /** Runs the action as part of the saved trace, or as it is when there is none to continue. */
  public static void continuing(@Nullable String traceParent, Runnable action) {
    Matcher saved = traceParent == null ? null : FORMAT.matcher(traceParent);
    if (saved == null || !saved.matches()) {
      action.run();
      return;
    }
    SpanContext parent =
        SpanContext.createFromRemoteParent(
            saved.group(1),
            saved.group(2),
            TraceFlags.fromHex(saved.group(3), 0),
            TraceState.getDefault());
    Context.current().with(Span.wrap(parent)).wrap(action).run();
  }
}
