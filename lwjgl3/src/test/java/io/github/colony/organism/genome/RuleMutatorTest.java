// src/test/java/io/github/colony/organism/genome/RuleMutatorTest.java
package io.github.colony.organism.genome;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class RuleMutatorTest {

    private static final Random RND = new Random(42);

    // ================= cleanupBrackets — аэральные =================

    @Test
    void cleanupBrackets_emptyRule_returnsEmpty() {
        assertThat(RuleMutator.cleanupBrackets("", false)).isEmpty();
    }

    @Test
    void cleanupBrackets_noBrackets_returnsAsIs() {
        assertThat(RuleMutator.cleanupBrackets("FXL+-", false)).isEqualTo("FXL+-");
    }

    @Test
    void cleanupBrackets_withAnchor_kept() {
        assertThat(RuleMutator.cleanupBrackets("F[+X]", false)).isEqualTo("F[+X]");
        assertThat(RuleMutator.cleanupBrackets("F[+L]", false)).isEqualTo("F[+L]");
        assertThat(RuleMutator.cleanupBrackets("F[+F]", false)).isEqualTo("F[+F]");
    }

    @Test
    void cleanupBrackets_withoutAnchor_removed() {
        // Скобка без якорей удаляется ВМЕСТЕ с содержимым —
        // это осознанно: [+] — бессмысленная ветка,
        // разворачивание в "+" изменило бы форму дерева.
        assertThat(RuleMutator.cleanupBrackets("F[+]", false)).isEqualTo("F");
        assertThat(RuleMutator.cleanupBrackets("F[-]", false)).isEqualTo("F");
        assertThat(RuleMutator.cleanupBrackets("F[]", false)).isEqualTo("F");
    }

    @Test
    void cleanupBrackets_nestedRemovesEmpty() {
        // Внутренняя [+] удаляется, внешняя с [+X] остаётся (X — якорь)
        assertThat(RuleMutator.cleanupBrackets("F[[+][+X]]", false)).isEqualTo("F[[+X]]");
    }

    @Test
    void cleanupBrackets_repeatedPass() {
        // F[[+]] → F[] → F
        assertThat(RuleMutator.cleanupBrackets("F[[+]]", false)).isEqualTo("F");
    }

    // ================= cleanupBrackets — корневые =================

    @Test
    void cleanupBrackets_root_LIsNotAnchor() {
        // В корнях L — не якорь. [ +L ] удаляется целиком (не "F+L").
        assertThat(RuleMutator.cleanupBrackets("F[+L]", true)).isEqualTo("F");
    }

    @Test
    void cleanupBrackets_root_XIsAnchor() {
        assertThat(RuleMutator.cleanupBrackets("F[+X]", true)).isEqualTo("F[+X]");
    }

    @Test
    void cleanupBrackets_root_FIsAnchor() {
        assertThat(RuleMutator.cleanupBrackets("F[+F]", true)).isEqualTo("F[+F]");
    }

    // ================= mutate: контракт =================

    @Test
    void mutate_emptyRule_insertProducesValidRule() {
        // insertSymbol на "" легально даёт "F"/"X"/... — это осмысленная мутация,
        // не «нейтральная». Поэтому тест не «всегда null», а «если non-null, то валидно».
        StructuralChromosome genes = new StructuralChromosome();
        Random rnd = new Random(42);
        for (int i = 0; i < 500; i++) {
            RuleMutator.MutationResult r = RuleMutator.mutate("", genes, rnd, false);
            if (r != null) {
                assertThat(r.before).isEmpty();
                assertThat(r.after).isNotEmpty();
                assertThat(r.after).doesNotContain("[");
                assertThat(r.after).doesNotContain("]");
            }
        }
    }

    @Test
    void mutate_rootMode_neverContainsL() {
        StructuralChromosome genes = new StructuralChromosome();
        for (int i = 0; i < 2000; i++) {
            RuleMutator.MutationResult r = RuleMutator.mutate("FX+-", genes, RND, true);
            if (r != null) {
                assertThat(r.after)
                    .as("root rule must not contain 'L'")
                    .doesNotContain("L");
            }
        }
    }

    @Test
    void mutate_aerialMode_canContainL() {
        StructuralChromosome genes = new StructuralChromosome();
        boolean sawL = false;
        for (int i = 0; i < 2000 && !sawL; i++) {
            RuleMutator.MutationResult r = RuleMutator.mutate("FX+-", genes, RND, false);
            if (r != null && r.after.indexOf('L') >= 0) sawL = true;
        }
        assertThat(sawL).as("aerial mode should be able to produce L").isTrue();
    }

    @Test
    void mutate_emptyRule_handlesGracefully() {
        StructuralChromosome genes = new StructuralChromosome();
        for (int i = 0; i < 100; i++) {
            RuleMutator.mutate("", genes, RND, false);
            RuleMutator.mutate("", genes, RND, true);
        }
    }

    @Test
    void mutate_afterDiffersFromBefore() {
        StructuralChromosome genes = new StructuralChromosome();
        for (int i = 0; i < 500; i++) {
            RuleMutator.MutationResult r = RuleMutator.mutate("FX+-", genes, RND, false);
            if (r != null) {
                assertThat(r.after).isNotEqualTo(r.before);
            }
        }
    }

    @Test
    void mutate_producesAllThreeTypes() {
        StructuralChromosome genes = new StructuralChromosome();
        boolean sawSub = false, sawIns = false, sawDel = false;
        for (int i = 0; i < 3000; i++) {
            RuleMutator.MutationResult r = RuleMutator.mutate("F[+X][-X]", genes, RND, false);
            if (r == null) continue;
            switch (r.type) {
                case SUBSTITUTE: sawSub = true; break;
                case INSERT:     sawIns = true; break;
                case DELETE:     sawDel = true; break;
            }
            if (sawSub && sawIns && sawDel) break;
        }
        assertThat(sawSub).as("SUBSTITUTE").isTrue();
        assertThat(sawIns).as("INSERT").isTrue();
        assertThat(sawDel).as("DELETE").isTrue();
    }

    @Test
    void mutate_substituteCanReturnDifferentChar() {
        StructuralChromosome genes = new StructuralChromosome();
        genes.weightF = 0;
        genes.weightSUB = 0;
        genes.weightL = 10;
        genes.weightPM = 0;
        boolean found = false;
        for (int i = 0; i < 5000; i++) {
            RuleMutator.MutationResult r = RuleMutator.mutate("X", genes, RND, false);
            if (r != null && r.type == RuleMutator.MutationResult.Type.SUBSTITUTE) {
                assertThat(r.after).isEqualTo("L");
                assertThat(r.oldChar).isEqualTo('X');
                assertThat(r.newChar).isEqualTo('L');
                found = true;
                break;
            }
        }
        assertThat(found).isTrue();
    }

    @Test
    void mutate_subtypeIsCorrect() {
        StructuralChromosome genes = new StructuralChromosome();
        genes.bracketMutationChance = 1f;  // всегда bracket
        for (int i = 0; i < 200; i++) {
            RuleMutator.MutationResult r = RuleMutator.mutate("F[+X]", genes, RND, false);
            if (r != null && r.type != RuleMutator.MutationResult.Type.SUBSTITUTE) {
                assertThat(r.subtype).isEqualTo("bracket");
            }
        }
        genes.bracketMutationChance = 0f;  // всегда symbol
        for (int i = 0; i < 200; i++) {
            RuleMutator.MutationResult r = RuleMutator.mutate("F[+X]", genes, RND, false);
            if (r != null && r.type != RuleMutator.MutationResult.Type.SUBSTITUTE) {
                assertThat(r.subtype).isEqualTo("symbol");
            }
        }
    }

    @Test
    void mutate_doesNotPanicOnRepeatedApplication() {
        StructuralChromosome genes = new StructuralChromosome();
        String rule = "F[+X][-X]";
        Random rnd = new Random(123);
        for (int i = 0; i < 1000; i++) {
            RuleMutator.MutationResult r = RuleMutator.mutate(rule, genes, rnd, false);
            if (r != null) rule = r.after;
            assertThat(rule.length()).isLessThan(500);  // разумный потолок
        }
    }
}
