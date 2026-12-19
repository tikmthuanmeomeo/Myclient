package dev.zenoware;

import net.minecraft.entity.attribute.EntityAttributeInstance;

public final class ReachAttributeOverride {
    private EntityAttributeInstance entityAttributeInstance;
    private double doubleValue;
    private double doubleValue2;

    public void apply(EntityAttributeInstance entityAttributeInstance2, double d) {
        if (entityAttributeInstance2 != this.entityAttributeInstance) {
            this.restore();
            this.entityAttributeInstance = entityAttributeInstance2;
            if (entityAttributeInstance2 != null) {
                this.doubleValue = entityAttributeInstance2.getBaseValue();
            }
        }
        if (this.entityAttributeInstance != null) {
            if (this.entityAttributeInstance.getBaseValue() != this.doubleValue2) {
                this.doubleValue = this.entityAttributeInstance.getBaseValue();
            }
            this.entityAttributeInstance.setBaseValue(d);
            this.doubleValue2 = d;
        }
    }

    public void restore() {
        if (this.entityAttributeInstance != null && this.entityAttributeInstance.getBaseValue() == this.doubleValue2) {
            this.entityAttributeInstance.setBaseValue(this.doubleValue);
        }
        this.entityAttributeInstance = null;
    }

    public void track(EntityAttributeInstance entityAttributeInstance3) {
        if (this.entityAttributeInstance == entityAttributeInstance3) {
            this.entityAttributeInstance = null;
        }
    }
}

