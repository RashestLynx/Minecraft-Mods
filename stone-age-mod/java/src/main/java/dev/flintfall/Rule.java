package dev.flintfall;

import dev.livingseasons.SeasonConfig;
import java.util.function.Predicate;

/** A part of the game that the settings of a world played as Normal can leave out. */
public record Rule(Predicate<SeasonConfig> is) {
    boolean on() { return is.test(SeasonConfig.INSTANCE); }
}
