package com.solarbiscuit.ratslabs.support;

/** Added to every BlockState by BlockStateBaseMixin. See SlabSupport for the flag layout and threading rules. */
public interface SlabSupportState {
    /** Support kind (low four bits) and cached slab type bits; see SlabSupport. */
    byte ratslabs$flags();

    void ratslabs$setFlags(byte flags);

    Object ratslabs$shapeCache();

    void ratslabs$setShapeCache(Object cache);
}
