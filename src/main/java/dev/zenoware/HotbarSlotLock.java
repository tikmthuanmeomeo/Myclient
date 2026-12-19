package dev.zenoware;

public final class HotbarSlotLock {
    private int intValue = -1;
    private int intValue2 = -1;

    public boolean isLocked() {
        return this.intValue2 >= 0;
    }

    public boolean isLockedSlot(int i) {
        return this.isLocked() && i == this.intValue2;
    }

    public void lock(int i2, int i3) {
        if (i2 >= 0 && i2 <= 8 && i3 >= 0 && i3 <= 8) {
            if (!this.isLocked()) {
                this.intValue = i2;
            }
        } else {
            throw new IllegalArgumentException("Hotbar slot");
        }
        this.intValue2 = i3;
    }

    public int restore(int i4, boolean flag) {
        int i5 = flag && i4 == this.intValue2 && this.intValue != this.intValue2 ? this.intValue : -1;
        this.reset();
        return i5;
    }

    public void reset() {
        this.intValue2 = -1;
        this.intValue = -1;
    }
}

