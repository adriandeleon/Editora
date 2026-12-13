package com.editora.ui;

import java.util.List;

import com.editora.fold.FoldRegions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What Fold Bodies folds in a Project Map card (Map gaps round 4, item 6). */
class MapCardFoldsTest {

    private static FoldRegions.Region r(int start, int end) {
        return new FoldRegions.Region(start, end);
    }

    @Test
    void aJavaTypeStaysOpenAndWhatIsInItFolds() {
        // class 8..26 { area 10..12, width 14..19 { if 15..17 }, Inner 21..25 { go 22..24 } }
        List<FoldRegions.Region> regions = List.of(r(10, 12), r(15, 17), r(14, 19), r(22, 24), r(21, 25), r(8, 26));
        assertEquals(List.of(r(10, 12), r(14, 19), r(21, 25)), MapCardFolds.bodies(regions, "java", 28));
    }

    @Test
    void aScriptsTopLevelFunctionsFoldAndADeclarationCardKeepsItsOwnDeclarationOpen() {
        List<FoldRegions.Region> functions = List.of(r(0, 3), r(2, 3), r(5, 9));
        assertEquals(List.of(r(0, 3), r(5, 9)), MapCardFolds.bodies(functions, "javascript", 12), "nothing kept open");
        // A card showing one function: its body spans the card, so what is in it folds instead.
        List<FoldRegions.Region> card = List.of(r(0, 9), r(2, 4), r(5, 8));
        assertEquals(List.of(r(2, 4), r(5, 8)), MapCardFolds.bodies(card, "javascript", 10));
        // A type with nothing in it folds whole: there is nothing to show inside.
        assertEquals(List.of(r(0, 2)), MapCardFolds.bodies(List.of(r(0, 2)), "java", 3));
    }

    @Test
    void aStyleOfItsOwnKeepsTheFold() {
        assertEquals(List.of(), MapCardFolds.keepCollapse(null, List.of()));
        assertEquals(List.of(), MapCardFolds.keepCollapse(List.of("exec-line"), List.of()));
        assertEquals(List.of("collapse"), MapCardFolds.keepCollapse(List.of("collapse"), List.of()));
        assertEquals(
                List.of("exec-line", "collapse"), MapCardFolds.keepCollapse(List.of("collapse"), List.of("exec-line")));
    }
}
