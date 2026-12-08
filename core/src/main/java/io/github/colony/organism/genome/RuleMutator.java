package io.github.colony.organism.genome;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * Алгоритмы мутации L-system-правил (SUBSTITUTE / INSERT / DELETE).
 * <p>
 * Чистые функции: ни UI, ни логирования; результат отдаётся наружу
 * (см. {@code StructureMutationLogger}).
 * Веса символов, bracketSizeDecay и bracketMutationChance берутся
 * из переданной {@link StructuralChromosome} (ОБЫЧНО — гены родителя,
 * т.е. значения ДО мутации).
 * <p>
 * После каждой мутации применяется {@link #cleanupBrackets}: удаляются
 * скобки без ориентиров (F/X/L для кроны, F/X для корней) и пустые {@code []}.
 * В {@link MutationResult#after} попадает правило ПОСЛЕ cleanup.
 * <p>
 * Корневые правила ({@code isRoot == true}) не содержат символ {@code L}:
 * он исключён из алфавита, из якорей и из веса. Смысл: листья под землёй
 * не фотосинтезируют.
 * <p>
 * Логирование — снаружи (см. {@code StructureMutationLogger}).
 */
// TODO разделить вероятности мутации корней и кроны так как мутации корней могут
//  слишком сильно портить репродуктивность при большом значении вероятности
public final class RuleMutator {

    /** Аэральные якоря — символы, ради которых скобка имеет смысл. */
    private static final char[] AERIAL_ANCHORS = {'F', 'X', 'L'};
    /** Корневые якоря — L в корнях не используется. */
    private static final char[] ROOT_ANCHORS = {'F', 'X'};

    /** Безопасный алфавит для кроны (без скобок). */
    private static final String AERIAL_ALPHABET = "FXL+-";
    /** Безопасный алфавит для корней (без L). */
    private static final String ROOT_ALPHABET = "FX+-";

    /** Максимальная длина правила. */
    private static final int MAX_RULE_LEN = 200;

    private RuleMutator() {}

    /**
     * Результат одного события мутации.
     * {@code after} — правило ПОСЛЕ cleanupBrackets.
     */
    public static class MutationResult {
        public enum Type { SUBSTITUTE, INSERT, DELETE }

        public final Type type;
        /** "bracket" / "symbol" / null (для SUBSTITUTE). */
        public final String subtype;
        /** Позиция (смысл зависит от типа — см. подметоды). */
        public final int pos;
        /** Старый символ (для SUBSTITUTE / DELETE symbol), иначе {@code '\0'}. */
        public final char oldChar;
        /** Новый символ (для SUBSTITUTE / INSERT symbol), иначе {@code '\0'}. */
        public final char newChar;
        public final String before;
        public final String after;
        /** true, если мутировало корневое правило (subterraneanRules). */
        public final boolean isRoot;

        public MutationResult(Type type, String subtype, int pos,
                              char oldChar, char newChar,
                              String before, String after, boolean isRoot) {
            this.type = type;
            this.subtype = subtype;
            this.pos = pos;
            this.oldChar = oldChar;
            this.newChar = newChar;
            this.before = before;
            this.after = after;
            this.isRoot = isRoot;
        }
    }

    /** Мутируемый контекст позиции/символов — заполняется подметодами. */
    private static class Ctx {
        int pos = -1;
        char oldChar = 0;
        char newChar = 0;
    }

    /**
     * Применить одну случайную мутацию к правилу.
     *
     * @param rule   исходное правило
     * @param genes  источник весов / decay / bracket chance
     *               (обычно гены РОДИТЕЛЯ — значения до мутации)
     * @param rnd    RNG
     * @param isRoot true — корневое правило (L исключён),
     *               false — аэральное
     * @return результат, либо null если мутация не удалась
     *         (нет безопасных символов, нет ориентиров, MAX_RULE_LEN, и т.п.)
     */
    public static MutationResult mutate(String rule, StructuralChromosome genes,
                                        Random rnd, boolean isRoot) {
        int type = rnd.nextInt(3);
        String before = rule;
        String after;
        String subtype = null;
        MutationResult.Type resultType;
        Ctx ctx = new Ctx();

        switch (type) {
            case 0:
                resultType = MutationResult.Type.SUBSTITUTE;
                after = substitute(rule, genes, rnd, ctx, isRoot);
                break;
            case 1:
                resultType = MutationResult.Type.INSERT;
                if (rnd.nextFloat() < genes.bracketMutationChance) {
                    subtype = "bracket";
                    after = insertBracket(rule, genes, rnd, ctx, isRoot);
                } else {
                    subtype = "symbol";
                    after = insertSymbol(rule, genes, rnd, ctx, isRoot);
                }
                break;
            case 2:
            default:
                resultType = MutationResult.Type.DELETE;
                if (rnd.nextFloat() < genes.bracketMutationChance) {
                    subtype = "bracket";
                    after = deleteBracket(rule, rnd, ctx);
                } else {
                    subtype = "symbol";
                    after = deleteSymbol(rule, genes, rnd, ctx, isRoot);
                }
                break;
        }

        if (after.equals(rule)) return null;

        String cleaned = cleanupBrackets(after, isRoot);
        if (cleaned.equals(before)) return null;  // нейтральная мутация

        return new MutationResult(resultType, subtype, ctx.pos,
            ctx.oldChar, ctx.newChar, before, cleaned, isRoot);
    }

    // ================= 1. SUBSTITUTE =================

    private static String substitute(String s, StructuralChromosome genes,
                                     Random rnd, Ctx ctx, boolean isRoot) {
        if (s.isEmpty()) return s;
        String alpha = alphabet(isRoot);
        List<Integer> validPositions = new ArrayList<>();
        for (int i = 0; i < s.length(); i++) {
            if (alpha.indexOf(s.charAt(i)) >= 0) validPositions.add(i);
        }
        if (validPositions.isEmpty()) return s;

        int pos = pickWeightedPosition(validPositions, s, genes, rnd, isRoot);
        char oldChar = s.charAt(pos);
        char newChar = pickWeightedChar(oldChar, genes, rnd, isRoot);

        ctx.pos = pos;
        ctx.oldChar = oldChar;
        ctx.newChar = newChar;
        return s.substring(0, pos) + newChar + s.substring(pos + 1);
    }

    // ================= 2. INSERT BRACKET =================

    private static String insertBracket(String s, StructuralChromosome genes,
                                        Random rnd, Ctx ctx, boolean isRoot) {
        if (s.isEmpty() || s.length() >= MAX_RULE_LEN) return s;

        int pos = rnd.nextInt(s.length());
        ctx.pos = pos;

        AnchorPosAndStep left, right;
        do {
            left = findLeftAnchor(s, pos, genes, rnd, isRoot);
            right = findRightAnchor(s, pos, genes, rnd, isRoot);
        } while (left.anchorPos == -1 && right.anchorPos == -1
            && (left.step != -1 || right.step != -1));

        if (left.step == -1 && right.step == -1) return s;

        boolean useLeft = false;
        if (left.anchorPos >= 0 && right.anchorPos >= 0) {
            useLeft = (left.step == right.step)
                ? rnd.nextBoolean()
                : left.step < right.step;
        } else if (left.anchorPos >= 0) {
            useLeft = true;
        }

        int open, close;
        if (useLeft) {
            open = left.anchorPos;
            close = pos + 1;
        } else {
            open = pos;
            close = right.anchorPos + 1;
        }
        return s.substring(0, open) + "[" + s.substring(open, close) + "]" + s.substring(close);
    }

    // ================= 3. DELETE BRACKET =================

    private static String deleteBracket(String s, Random rnd, Ctx ctx) {
        List<Integer> opens = new ArrayList<>();
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '[') opens.add(i);
        }
        if (opens.isEmpty()) return s;

        int open = opens.get(rnd.nextInt(opens.size()));
        int depth = 0, close = -1;
        for (int i = open; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '[') depth++;
            else if (c == ']') {
                depth--;
                if (depth == 0) { close = i; break; }
            }
        }
        if (close < 0) return s;

        ctx.pos = open;
        return s.substring(0, open) + s.substring(open + 1, close) + s.substring(close + 1);
    }

    // ================= 2b. INSERT SYMBOL =================

    private static String insertSymbol(String s, StructuralChromosome genes,
                                       Random rnd, Ctx ctx, boolean isRoot) {
        if (s.length() >= MAX_RULE_LEN) return s;
        int pos = rnd.nextInt(s.length() + 1);
        char newChar = pickWeightedChar('\0', genes, rnd, isRoot);
        ctx.pos = pos;
        ctx.newChar = newChar;
        return s.substring(0, pos) + newChar + s.substring(pos);
    }

    // ================= 3b. DELETE SYMBOL =================

    private static String deleteSymbol(String s, StructuralChromosome genes,
                                       Random rnd, Ctx ctx, boolean isRoot) {
        if (s.isEmpty()) return s;
        String alpha = alphabet(isRoot);
        List<Integer> validPositions = new ArrayList<>();
        for (int i = 0; i < s.length(); i++) {
            if (alpha.indexOf(s.charAt(i)) >= 0) validPositions.add(i);
        }
        if (validPositions.isEmpty()) return s;

        int pos = pickWeightedPosition(validPositions, s, genes, rnd, isRoot);
        char oldChar = s.charAt(pos);
        ctx.pos = pos;
        ctx.oldChar = oldChar;
        return s.substring(0, pos) + s.substring(pos + 1);
    }

    // ================= CLEANUP =================

    /**
     * Удалить бесполезные скобки. Для корней L не считается якорем
     * (L в корнях не используется), поэтому скобка с единственным L
     * будет удалена. Повторяет проход до стабилизации.
     * <p>
     * Package-private — для тестов.
     */
    static String cleanupBrackets(String s, boolean isRoot) {
        if (s.isEmpty() || s.indexOf('[') < 0) return s;
        String prev;
        do {
            prev = s;
            s = cleanupBracketsOnce(s, isRoot);
        } while (!s.equals(prev));
        return s;
    }

    private static String cleanupBracketsOnce(String s, boolean isRoot) {
        StringBuilder result = new StringBuilder();
        Deque<Integer> stack = new ArrayDeque<>();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '[') {
                stack.push(result.length());
                result.append(c);
            } else if (c == ']' && !stack.isEmpty()) {
                int openInResult = stack.pop();
                String content = result.substring(openInResult + 1);
                if (hasAnchor(content, isRoot)) result.append(c);
                else result.setLength(openInResult);
            } else {
                result.append(c);
            }
        }
        return result.toString();
    }

    // ================= ANCHORS =================

    private static AnchorPosAndStep findLeftAnchor(String s, int pos,
                                                   StructuralChromosome genes,
                                                   Random rnd, boolean isRoot) {
        boolean foundAny = false;
        for (int i = pos - 1; i >= 0; i--) {
            if (!isAnchor(s.charAt(i), isRoot)) continue;
            foundAny = true;
            if (rnd.nextFloat() < genes.bracketSizeDecay) {
                return new AnchorPosAndStep(i, pos - 1 - i);
            }
        }
        return new AnchorPosAndStep(-1, foundAny ? 0 : -1);
    }

    private static AnchorPosAndStep findRightAnchor(String s, int pos,
                                                    StructuralChromosome genes,
                                                    Random rnd, boolean isRoot) {
        boolean foundAny = false;
        for (int i = pos + 1; i < s.length(); i++) {
            if (!isAnchor(s.charAt(i), isRoot)) continue;
            foundAny = true;
            if (rnd.nextFloat() < genes.bracketSizeDecay) {
                return new AnchorPosAndStep(i, i - pos - 1);
            }
        }
        return new AnchorPosAndStep(-1, foundAny ? 0 : -1);
    }

    // ================= ВЗВЕШЕННЫЙ ВЫБОР =================

    private static int pickWeightedPosition(List<Integer> positions, String s,
                                            StructuralChromosome genes,
                                            Random rnd, boolean isRoot) {
        float total = 0f;
        for (int p : positions) total += weightOf(s.charAt(p), genes, isRoot);
        if (total <= 0f) return positions.get(rnd.nextInt(positions.size()));

        float roll = rnd.nextFloat() * total;
        for (int p : positions) {
            float w = weightOf(s.charAt(p), genes, isRoot);
            if (roll < w) return p;
            roll -= w;
        }
        return positions.get(positions.size() - 1);
    }

    /**
     * Взвешенный выбор символа.
     * Для корней {@code L} полностью исключён (вес 0, не в fallback).
     *
     * @param exclude символ для исключения; {@code '\0'} — не исключать.
     *                Для {@code '+/-'} исключается вся категория (симметрия).
     */
    private static char pickWeightedChar(char exclude, StructuralChromosome genes,
                                         Random rnd, boolean isRoot) {
        float wF  = exclude == 'F' ? 0f : genes.weightF;
        float wSub = exclude == 'X' ? 0f : genes.weightSUB;
        float wL  = (isRoot || exclude == 'L') ? 0f : genes.weightL;
        float wPM = (exclude == '+' || exclude == '-') ? 0f : genes.weightPM;

        float total = wF + wSub + wL + wPM;
        if (total <= 0f) {
            String alpha = alphabet(isRoot);
            return alpha.charAt(rnd.nextInt(alpha.length()));
        }

        float roll = rnd.nextFloat() * total;
        if (roll < wF) return 'F';
        roll -= wF;
        if (roll < wSub) return 'X';
        roll -= wSub;
        if (roll < wL) return 'L';
        return rnd.nextBoolean() ? '+' : '-';
    }

    private static float weightOf(char c, StructuralChromosome genes, boolean isRoot) {
        switch (c) {
            case 'F': return genes.weightF;
            case 'X': return genes.weightSUB;
            case 'L': return isRoot ? 0f : genes.weightL;
            case '+':
            case '-': return genes.weightPM;
            default:  return 0f;
        }
    }

    private static String alphabet(boolean isRoot) {
        return isRoot ? ROOT_ALPHABET : AERIAL_ALPHABET;
    }

    private static boolean isAnchor(char c, boolean isRoot) {
        if (isRoot) {
            for (char a : ROOT_ANCHORS) if (c == a) return true;
        } else {
            for (char a : AERIAL_ANCHORS) if (c == a) return true;
        }
        return false;
    }

    private static boolean hasAnchor(String content, boolean isRoot) {
        for (int i = 0; i < content.length(); i++) {
            if (isAnchor(content.charAt(i), isRoot)) return true;
        }
        return false;
    }

    // ================= DTO =================

    /**
     * Результат поиска ориентира.
     * step >= 0 — найден и сработал; 0 — есть, но не сработал; -1 — нет.
     */
    private static class AnchorPosAndStep {
        final int anchorPos;
        final int step;
        AnchorPosAndStep(int anchorPos, int step) {
            this.anchorPos = anchorPos;
            this.step = step;
        }
    }
}
