package dev.sprintbridge.core;

import dev.sprintbridge.core.AimRandom;

/** Planned contacts are shared by the input dispatcher and the flat-stroke predictor. */
public final class ClickCadence {
    // Drag-click sequences: each drag holds one exact rate in 25..30 cps for
    // 6..10 clicks, then the next drag picks its own rate. Placements and the
    // click sounds both fire on these contacts, so they stay in step.
    private static final int DRAG_MIN_CPS = 25, DRAG_MAX_CPS = 30;
    private final double[] contacts = new double[32];
    private int head;
    private double spacing;
    private int dragRate = 28, dragLeft;

    public ClickCadence copy() {
        ClickCadence result = new ClickCadence();
        System.arraycopy(contacts, 0, result.contacts, 0, contacts.length);
        result.head = head;
        result.spacing = spacing;
        result.dragRate = dragRate;
        result.dragLeft = dragLeft;
        return result;
    }

    public void start(long sample) {
        start(sample, 0);
    }

    public void start(long sample, int contactsPerTick) {
        spacing = contactsPerTick == 0 ? 0 : TurnPath.SAMPLES_PER_TICK / (double)contactsPerTick;
        head = 0;
        contacts[0] = sample;
        for (int i = 1; i < contacts.length; i++) contacts[i] = contacts[i-1] + interval();
    }

    /** Fixed-interval schedule (used for the 4-tick held-use cadence of 0 CPS Dao Telly). */
    public void startEvery(long sample, long intervalSamples) {
        spacing = intervalSamples;
        head = 0;
        contacts[0] = sample;
        for (int i = 1; i < contacts.length; i++) contacts[i] = contacts[i-1] + spacing;
    }

    private double interval() {
        if (spacing > 0) return spacing;
        if (dragLeft <= 0) {
            dragRate = DRAG_MIN_CPS + AimRandom.current().nextInt(DRAG_MAX_CPS - DRAG_MIN_CPS + 1);
            dragLeft = 6 + AimRandom.current().nextInt(5);
        }
        dragLeft--;
        return 8000.0 / dragRate;
    }

    public long contact(int index) { return (long) Math.ceil(contacts[(head + index) % contacts.length]); }
    public long nextContact() { return contact(0); }

    /** Keep all planned click intervals when moving the opening stroke later. */
    public void shift(long samples) {
        for (int i = 0; i < contacts.length; i++) contacts[i] += samples;
    }

    public void consume() {
        int tail = (head + contacts.length - 1) % contacts.length;
        contacts[head] = contacts[tail] + interval();
        head = (head + 1) % contacts.length;
    }

    public int contactsThrough(long sample) {
        int count = 0;
        while (nextContact() <= sample) { consume(); count++; }
        return count;
    }
}
