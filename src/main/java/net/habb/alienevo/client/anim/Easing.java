package net.habb.alienevo.client.anim;

import java.util.Locale;

/** The easing curves of Palladium 4, including its quirk of using the "back" curve for {@code outBounce}. */
public final class Easing {
    private static final float C1 = 1.70158F;
    private static final float C2 = C1 * 1.525F;
    private static final float C3 = C1 + 1;
    private static final float C4 = (float) ((2 * Math.PI) / 3);
    private static final float C5 = (float) ((2 * Math.PI) / 4.5);

    private Easing() {
    }

    public static float apply(String name, float x) {
        if (name.equals("step")) {
            return 0F;
        }
        if (name.length() < 4) {
            return x;
        }
        if (name.substring(0, 4).equalsIgnoreCase("ease")) {
            name = name.substring(4);
        }
        return switch (name.toUpperCase(Locale.ROOT)) {
            case "CONSTANT" -> 0F;
            case "INSINE" -> (float) (1 - Math.cos((x * Math.PI) / 2));
            case "OUTSINE" -> (float) Math.sin((x * Math.PI) / 2);
            case "INOUTSINE" -> (float) (-(Math.cos(Math.PI * x) - 1) / 2);
            case "INCUBIC" -> x * x * x;
            case "OUTCUBIC" -> (float) (1 - Math.pow(1 - x, 3));
            case "INOUTCUBIC" -> (float) (x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2);
            case "INQUAD" -> x * x;
            case "OUTQUAD" -> 1 - (1 - x) * (1 - x);
            case "INOUTQUAD" -> (float) (x < 0.5 ? 2 * x * x : 1 - Math.pow(-2 * x + 2, 2) / 2);
            case "INQUART" -> x * x * x * x;
            case "OUTQUART" -> (float) (1 - Math.pow(1 - x, 4));
            case "INOUTQUART" -> (float) (x < 0.5 ? 8 * x * x * x * x : 1 - Math.pow(-2 * x + 2, 4) / 2);
            case "INQUINT" -> x * x * x * x * x;
            case "OUTQUINT" -> (float) (1 - Math.pow(1 - x, 5));
            case "INOUTQUINT" -> (float) (x < 0.5 ? 16 * x * x * x * x * x : 1 - Math.pow(-2 * x + 2, 5) / 2);
            case "INEXPO" -> (float) (x == 0 ? 0 : Math.pow(2, 10 * x - 10));
            case "OUTEXPO" -> (float) (x == 1 ? 1 : 1 - Math.pow(2, -10 * x));
            case "INOUTEXPO" -> (float) (x == 0 ? 0 : x == 1 ? 1
                    : x < 0.5 ? Math.pow(2, 20 * x - 10) / 2 : (2 - Math.pow(2, -20 * x + 10)) / 2);
            case "INCIRC" -> (float) (1 - Math.sqrt(1 - Math.pow(x, 2)));
            case "OUTCIRC" -> (float) Math.sqrt(1 - Math.pow(x - 1, 2));
            case "INOUTCIRC" -> (float) (x < 0.5 ? (1 - Math.sqrt(1 - Math.pow(2 * x, 2))) / 2
                    : (Math.sqrt(1 - Math.pow(-2 * x + 2, 2)) + 1) / 2);
            case "INBACK" -> C3 * x * x * x - C1 * x * x;
            case "OUTBACK", "OUTBOUNCE" -> (float) (1 + C3 * Math.pow(x - 1, 3) + C1 * Math.pow(x - 1, 2));
            case "INOUTBACK" -> (float) (x < 0.5 ? (Math.pow(2 * x, 2) * ((C2 + 1) * 2 * x - C2)) / 2
                    : (Math.pow(2 * x - 2, 2) * ((C2 + 1) * (x * 2 - 2) + C2) + 2) / 2);
            case "INELASTIC" -> (float) (x == 0 ? 0 : x == 1 ? 1
                    : -Math.pow(2, 10 * x - 10) * Math.sin((x * 10 - 10.75) * C4));
            case "OUTELASTIC" -> (float) (x == 0 ? 0 : x == 1 ? 1
                    : Math.pow(2, -10 * x) * Math.sin((x * 10 - 0.75) * C4) + 1);
            case "INOUTELASTIC" -> (float) (x == 0 ? 0 : x == 1 ? 1
                    : x < 0.5 ? -(Math.pow(2, 20 * x - 10) * Math.sin((20 * x - 11.125) * C5)) / 2
                    : (Math.pow(2, -20 * x + 10) * Math.sin((20 * x - 11.125) * C5)) / 2 + 1);
            case "INBOUNCE" -> 1 - outBounce(1 - x);
            case "INOUTBOUNCE" -> x < 0.5 ? (1 - outBounce(1 - 2 * x)) / 2 : (1 + outBounce(2 * x - 1)) / 2;
            default -> x;
        };
    }

    private static float outBounce(float x) {
        float n1 = 7.5625F;
        float d1 = 2.75F;
        if (x < 1 / d1) {
            return n1 * x * x;
        } else if (x < 2 / d1) {
            return (float) (n1 * (x -= 1.5F / d1) * x + 0.75);
        } else if (x < 2.5 / d1) {
            return (float) (n1 * (x -= 2.25F / d1) * x + 0.9375);
        }
        return (float) (n1 * (x -= 2.625F / d1) * x + 0.984375);
    }
}
