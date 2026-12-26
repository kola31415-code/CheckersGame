package com.checkersgame;

/** User-selectable rule switches for the current game. */
public final class RulesConfig {
    public boolean mandatoryCapture = true;
    public boolean menCaptureBackward = true;
    public boolean turkishStrike = true;
    public boolean promotionContinuesAsKing = true;
    public boolean majorityCapture = false;

    public RulesConfig copy() {
        RulesConfig result = new RulesConfig();
        result.mandatoryCapture = mandatoryCapture;
        result.menCaptureBackward = menCaptureBackward;
        result.turkishStrike = turkishStrike;
        result.promotionContinuesAsKing = promotionContinuesAsKing;
        result.majorityCapture = majorityCapture;
        return result;
    }

    public static RulesConfig defaults() {
        return new RulesConfig();
    }
}
