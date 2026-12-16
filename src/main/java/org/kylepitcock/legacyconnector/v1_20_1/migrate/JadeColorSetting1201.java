package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import org.apache.commons.lang3.mutable.MutableObject;

/**
 * Jade 11's (1.20.1) {@code JadeBeforeRenderCallback.ColorSetting}, which Jade 15 (1.21.1) dropped with the parameter that carried it
 * (lib-classes.tsv renames the class to this one). A 1.20.1 before-render callback gets a fresh one filled as Jade 11 filled it (alpha 1, the
 * current theme), so code that reads or sets its fields runs. LOSS: Jade 15 has no per-callback alpha or theme, so what the callback sets is not
 * applied to the tooltip.
 */
public class JadeColorSetting1201 {
    public float alpha = 1F;
    /** Typed {@code MutableObject<snownee.jade.api.theme.Theme>} in Jade 11. */
    @SuppressWarnings("rawtypes")
    public MutableObject theme = new MutableObject<>();

    public JadeColorSetting1201() {}
}
