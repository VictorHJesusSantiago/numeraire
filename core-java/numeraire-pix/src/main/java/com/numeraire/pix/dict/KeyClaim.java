package com.numeraire.pix.dict;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A claim on a Pix key: someone asking for a key that is registered to somebody else.
 *
 * <p>The DICT holds one account per key, so every registration of a key that already exists is a
 * dispute between two parties, and the mechanism has to resolve it without a human. Two kinds:
 *
 * <ul>
 *   <li><b>Portability</b> -- the same person moving their own key to another institution. The
 *       claimant is the owner and the current holder is a bank losing a customer.
 *   <li><b>Ownership</b> -- a different person claiming the key is theirs. This is the phone number
 *       that was disconnected and reassigned: the new subscriber is entitled to it, and the
 *       previous one had a Pix key registered against it.
 * </ul>
 *
 * <p><b>Silence completes the claim.</b> Seven days, and if the current holder does not respond the
 * key moves. That default is the whole design: a bank that could block a portability by ignoring it
 * would ignore every one, and the customer would be trapped at the institution that is worst at
 * answering.
 *
 * <p>The reverse default would be worse in the other direction, which is why the ownership case has
 * a second stage: after the holder confirms, there is a further period before the key actually
 * moves, so a customer whose number really was reassigned has notice rather than discovering their
 * key gone.
 */
public final class KeyClaim {

    /** How long the current holder has to respond. */
    public static final int RESOLUTION_DAYS = 7;

    /** How long after confirmation before the key actually moves. */
    public static final int COMPLETION_DAYS = 7;

    private final String key;
    private final Type type;
    private final String claimantIspb;
    private final String holderIspb;
    private final Instant openedAt;

    private Status status = Status.OPEN;
    private Instant respondedAt;
    private Instant completedAt;
    private String reason;
    private final List<String> history = new ArrayList<>();

    public enum Type {
        /** The same person, moving their key to another institution. */
        PORTABILITY,
        /** A different person, claiming the key belongs to them. */
        OWNERSHIP
    }

    public enum Status {
        /** Waiting for the current holder. */
        OPEN,
        /** The holder agreed, or did not answer in time. */
        WAITING_RESOLUTION,
        /** The key moved. */
        COMPLETED,
        /** The holder refused with a reason, or the claimant withdrew. */
        CANCELLED
    }

    public KeyClaim(
            String key, Type type, String claimantIspb, String holderIspb, Instant openedAt) {
        this.key = Objects.requireNonNull(key, "key");
        this.type = Objects.requireNonNull(type, "type");
        this.claimantIspb = Objects.requireNonNull(claimantIspb, "claimantIspb");
        this.holderIspb = Objects.requireNonNull(holderIspb, "holderIspb");
        this.openedAt = Objects.requireNonNull(openedAt, "openedAt");

        if (claimantIspb.equals(holderIspb)) {
            throw new IllegalArgumentException(
                    "a claim against oneself is a re-registration, not a claim");
        }
        history.add(openedAt + " opened: " + type + " from " + holderIspb + " to " + claimantIspb);
    }

    // ------------------------------------------------------------------ the resolution

    /** When the holder must have answered by. */
    public Instant resolutionDeadline() {
        return openedAt.plus(RESOLUTION_DAYS, ChronoUnit.DAYS);
    }

    public boolean isResolutionOverdue(Instant now) {
        return status == Status.OPEN && now.isAfter(resolutionDeadline());
    }

    /**
     * The current holder agrees.
     *
     * <p>For a portability this is a bank confirming its customer asked to leave. For an ownership
     * claim it is a bank confirming its customer is not the rightful holder -- which is far rarer
     * and usually happens when the customer themselves confirms.
     */
    public void confirm(Instant at) {
        requireOpen(at);
        this.status = Status.WAITING_RESOLUTION;
        this.respondedAt = at;
        history.add(at + " confirmed by the current holder");
    }

    /**
     * The current holder refuses, with a reason.
     *
     * <p>A refusal ends the claim. The claimant's recourse is not another claim -- it is the
     * institution's own dispute process, and beyond that the central bank's.
     */
    public void reject(Instant at, String reasonGiven) {
        requireOpen(at);
        this.status = Status.CANCELLED;
        this.respondedAt = at;
        this.reason = reasonGiven;
        history.add(at + " rejected: " + reasonGiven);
    }

    /**
     * Nobody answered, so the claim proceeds.
     *
     * <p>The default that makes the mechanism work. A bank that could block a portability by
     * ignoring it would ignore every one.
     */
    public void resolveBySilence(Instant at) {
        if (status != Status.OPEN) {
            throw new IllegalStateException("this claim is " + status);
        }
        if (!isResolutionOverdue(at)) {
            throw new IllegalStateException(
                    "the holder has until " + resolutionDeadline() + " to respond");
        }
        this.status = Status.WAITING_RESOLUTION;
        this.respondedAt = at;
        history.add(at + " resolved by silence: the holder did not respond within "
                + RESOLUTION_DAYS + " days");
    }

    /** The claimant gives up before it resolves. */
    public void withdraw(Instant at) {
        if (status == Status.COMPLETED) {
            throw new IllegalStateException("the key has already moved");
        }
        this.status = Status.CANCELLED;
        this.reason = "withdrawn by the claimant";
        history.add(at + " withdrawn by the claimant");
    }

    // ------------------------------------------------------------------ completion

    /**
     * When the key actually moves.
     *
     * <p>A portability completes as soon as it resolves: the owner asked for it. An ownership claim
     * waits a further period, so a customer whose number really was reassigned has notice rather
     * than discovering their key gone.
     */
    public Optional<Instant> completionDate() {
        if (respondedAt == null) {
            return Optional.empty();
        }
        return Optional.of(type == Type.PORTABILITY
                ? respondedAt
                : respondedAt.plus(COMPLETION_DAYS, ChronoUnit.DAYS));
    }

    public void complete(Instant at) {
        if (status != Status.WAITING_RESOLUTION) {
            throw new IllegalStateException("a claim in " + status + " does not complete");
        }
        Instant due = completionDate().orElseThrow();
        if (at.isBefore(due)) {
            throw new IllegalStateException("the key moves on " + due + ", not before");
        }
        this.status = Status.COMPLETED;
        this.completedAt = at;
        history.add(at + " completed: the key now belongs to " + claimantIspb);
    }

    private void requireOpen(Instant at) {
        if (status != Status.OPEN) {
            throw new IllegalStateException("this claim is " + status);
        }
        if (isResolutionOverdue(at)) {
            throw new IllegalStateException("the response window closed on " + resolutionDeadline());
        }
    }

    // ------------------------------------------------------------------ reading

    public String key() {
        return key;
    }

    public Type type() {
        return type;
    }

    public String claimantIspb() {
        return claimantIspb;
    }

    public String holderIspb() {
        return holderIspb;
    }

    public Status status() {
        return status;
    }

    public Optional<Instant> respondedAt() {
        return Optional.ofNullable(respondedAt);
    }

    public Optional<Instant> completedAt() {
        return Optional.ofNullable(completedAt);
    }

    public Optional<String> reason() {
        return Optional.ofNullable(reason);
    }

    public boolean isOpen() {
        return status == Status.OPEN || status == Status.WAITING_RESOLUTION;
    }

    public List<String> history() {
        return List.copyOf(history);
    }

    @Override
    public String toString() {
        return "KeyClaim[" + key + " " + type + " " + holderIspb + " -> " + claimantIspb
                + ", " + status + "]";
    }
}
