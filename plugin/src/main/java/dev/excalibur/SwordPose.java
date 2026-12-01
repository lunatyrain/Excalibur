package dev.excalibur;

import org.joml.Quaternionf;

/**
 * Orientation maths for the flat Excalibur sprite shown through an ItemDisplay.
 * (Same numbers DivineJudgement uses: the sprite blade is mirrored in the transform's frame.)
 */
final class SwordPose {
    private SwordPose() {}

    static final float TIP_X = -0.421875f, TIP_Y = 0.453125f;
    /** Rotation about Z that points the blade straight down. */
    static final float DOWN_ROT = (float) Math.toRadians(133.958);
    /** Rotation about Z that points the blade straight up. */
    static final float UP_ROT = DOWN_ROT - (float) Math.PI;

    /** How far the blade tip sits BELOW the sprite centre when the blade points down, at the given scale. */
    static float tipBelowCenter(float scale) {
        float c = (float) Math.cos(DOWN_ROT), s = (float) Math.sin(DOWN_ROT);
        float ry = TIP_X * s + TIP_Y * c;
        return -ry * scale;
    }

    /** Horizontal tip offset (in the display's own frame) when pointing down. */
    static float tipSide(float scale) {
        float c = (float) Math.cos(DOWN_ROT), s = (float) Math.sin(DOWN_ROT);
        return (TIP_X * c - TIP_Y * s) * scale;
    }

    /** Blade up, spun around the vertical axis (coin spin). */
    static Quaternionf upSpin(float spin) {
        return new Quaternionf().rotateY(spin).rotateZ(UP_ROT);
    }
}
