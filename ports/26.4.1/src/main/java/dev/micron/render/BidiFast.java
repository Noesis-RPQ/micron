package dev.micron.render;

import java.util.Optional;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringDecomposer;
import net.minecraft.util.Unit;

public final class BidiFast {
    public static FormattedCharSequence tryLtr(FormattedText text) {
        if (text == null) return null;
        var probe = new Probe();
        if (text.visit(probe, Unit.INSTANCE, Style.EMPTY).isPresent()) return null;
        if (probe.count == 0) return FormattedCharSequence.EMPTY;
        if (probe.count == 1) return chunk(probe.firstText, probe.firstStyle);
        if (probe.count == 2) {
            return FormattedCharSequence.composite(
                chunk(probe.firstText, probe.firstStyle),
                chunk(probe.secondText, probe.secondStyle));
        }
        return sink -> StringDecomposer.iterateFormatted(text, Style.EMPTY, sink);
    }

    private static FormattedCharSequence chunk(String s, Style style) {
        return s.indexOf('\u00a7') < 0
            ? FormattedCharSequence.forward(s, style)
            : sink -> StringDecomposer.iterateFormatted(s, style, sink);
    }

    private static boolean pureLtr(String s) {
        for (int i = 0, n = s.length(); i < n; i++) {
            char c = s.charAt(i);
            if (c >= 0x0590 || (c < 0x20 && c != '\t')) return false;
        }
        return true;
    }

    private static final class Probe implements FormattedText.StyledContentConsumer<Unit> {
        int count;
        String firstText, secondText;
        Style firstStyle, secondStyle;

        @Override public Optional<Unit> accept(Style style, String content) {
            if (!pureLtr(content)) return FormattedText.STOP_ITERATION;
            if (!content.isEmpty()) {
                int c = count++;
                if (c == 0) {
                    firstText = content;
                    firstStyle = style;
                } else if (c == 1) {
                    secondText = content;
                    secondStyle = style;
                }
            }
            return Optional.empty();
        }
    }

    private BidiFast() {}
}
