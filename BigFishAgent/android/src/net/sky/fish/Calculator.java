package net.sky.fish;

import java.math.BigDecimal;
import java.math.MathContext;

/** Small decimal grammar. No scripting engine, variables or file I/O. */
final class Calculator {
    private static final MathContext MC = MathContext.DECIMAL128;
    private final String s;
    private int at;
    private Calculator(String expression) {
        s = expression.replace('×','*').replace('÷','/').replace('−','-')
                .replace('（','(').replace('）',')');
    }
    static String run(String expression) {
        if (expression.length() > 160) throw new IllegalArgumentException();
        Calculator p = new Calculator(expression);
        BigDecimal r = p.sum(0).stripTrailingZeros();
        p.skip();
        if (p.at != p.s.length() || Math.abs(r.scale()) > 200) throw new IllegalArgumentException();
        return r.toPlainString();
    }
    private void skip() {
        while (at < s.length() && Character.isWhitespace(s.charAt(at))) at++;
    }
    private boolean take(char c) {
        skip();
        if (at >= s.length() || s.charAt(at) != c) return false;
        at++;
        return true;
    }
    private BigDecimal sum(int depth) {
        BigDecimal result = product(depth);
        while (true) {
            if (take('+')) result = result.add(product(depth), MC);
            else if (take('-')) result = result.subtract(product(depth), MC);
            else return result;
        }
    }
    private BigDecimal product(int depth) {
        BigDecimal result = factor(depth);
        while (true) {
            if (take('*')) result = result.multiply(factor(depth), MC);
            else if (take('/')) result = result.divide(factor(depth), MC);
            else return result;
        }
    }
    private BigDecimal factor(int depth) {
        if (depth > 16) throw new IllegalArgumentException();
        if (take('-')) return factor(depth+1).negate();
        if (take('+')) return factor(depth+1);
        BigDecimal result;
        if (take('(')) {
            result = sum(depth+1);
            if (!take(')')) throw new IllegalArgumentException();
        } else {
            int start = at;
            while (at < s.length() && ("0123456789.".indexOf(s.charAt(at)) >= 0)) at++;
            if (start == at || at-start > 34) throw new IllegalArgumentException();
            result = new BigDecimal(s.substring(start,at), MC);
        }
        return take('%') ? result.movePointLeft(2) : result;
    }
}
