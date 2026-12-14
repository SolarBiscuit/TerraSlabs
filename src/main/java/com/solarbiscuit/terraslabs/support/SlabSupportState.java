package com.solarbiscuit.terraslabs.support;

/** Added to every BlockState by BlockStateBaseMixin. See SlabSupport for the flag layout and threading rules. */
public interface SlabSupportState {
    /** Support kind (low four bits) and cached slab type bits; see SlabSupport. */
    byte terraslabs$flags();

    void terraslabs$setFlags(byte flags);

    Object terraslabs$shapeCache();

    void terraslabs$setShapeCache(Object cache);
}
