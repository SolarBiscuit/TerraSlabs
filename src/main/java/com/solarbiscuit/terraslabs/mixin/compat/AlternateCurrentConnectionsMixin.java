package com.solarbiscuit.terraslabs.mixin.compat;

import alternate.current.wire.Node;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.solarbiscuit.terraslabs.support.SlabSupport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Alternate Current replaces vanilla's dust power logic, so TerraSlabs' vanilla hooks never run with it installed. In its
 * connection rules, dust passes power down a step only if it stands on a conducting block, and up a step only if the
 * block in between conducts; a slab does neither, so power climbed onto slabs but never came back down. Count a bottom
 * slab as conducting for those two checks (the block under the dust, and the block beside it), and only for wire
 * connections: slabs still don't carry power to anything else.
 */
@Pseudo
@Mixin(targets = "alternate.current.wire.WireConnectionManager", remap = false)
public abstract class AlternateCurrentConnectionsMixin {
    @WrapOperation(method = "set", remap = false, at = {
            @At(value = "INVOKE", target = "Lalternate/current/wire/Node;isConductor()Z", ordinal = 0, remap = false),
            @At(value = "INVOKE", target = "Lalternate/current/wire/Node;isConductor()Z", ordinal = 2, remap = false)
    })
    private boolean terraslabs$slabConductsForWires(Node node, Operation<Boolean> original) {
        return original.call(node) || SlabSupport.isBottomSlab(((AlternateCurrentNodeAccessor) (Object) node).terraslabs$state());
    }
}
