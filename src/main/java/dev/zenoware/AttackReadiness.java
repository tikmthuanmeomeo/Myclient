package dev.zenoware;

public final class AttackReadiness {
    public static State evaluate(int i, boolean flag, boolean flag2) {
        if (flag && i >= 0 && i <= 20) {
            return flag2 ? State.READY : State.WAIT;
        }
        return State.CANCEL;
    }

    private AttackReadiness() {
    }

    public static enum State {
        CANCEL,
        WAIT,
        READY;

    }
}

