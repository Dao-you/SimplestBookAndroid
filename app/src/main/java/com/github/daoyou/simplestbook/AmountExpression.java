package com.github.daoyou.simplestbook;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class AmountExpression {
    private AmountExpression() {
    }

    static int evaluateToInt(String expression) {
        Parser parser = new Parser(expression);
        BigDecimal value = parser.parseExpression();
        parser.skipSpaces();
        if (!parser.isAtEnd()) {
            throw new IllegalArgumentException("無法辨識的算式");
        }
        try {
            return value.setScale(0, RoundingMode.HALF_UP).intValueExact();
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("金額超出可用範圍", e);
        }
    }

    private static final class Parser {
        private final String input;
        private int position;

        Parser(String input) {
            this.input = input == null ? "" : input.replace('×', '*').replace('÷', '/');
        }

        BigDecimal parseExpression() {
            BigDecimal value = parseTerm();
            while (true) {
                skipSpaces();
                if (match('+')) {
                    value = value.add(parseTerm());
                } else if (match('-')) {
                    value = value.subtract(parseTerm());
                } else {
                    return value;
                }
            }
        }

        private BigDecimal parseTerm() {
            BigDecimal value = parseNumber();
            while (true) {
                skipSpaces();
                if (match('*')) {
                    value = value.multiply(parseNumber());
                } else if (match('/')) {
                    BigDecimal divisor = parseNumber();
                    if (divisor.compareTo(BigDecimal.ZERO) == 0) {
                        throw new IllegalArgumentException("不能除以零");
                    }
                    value = value.divide(divisor, 10, RoundingMode.HALF_UP);
                } else {
                    return value;
                }
            }
        }

        private BigDecimal parseNumber() {
            skipSpaces();
            boolean negative = match('-');
            int start = position;
            while (!isAtEnd() && Character.isDigit(input.charAt(position))) {
                position++;
            }
            if (start == position) {
                throw new IllegalArgumentException("算式尚未完成");
            }
            BigDecimal value = new BigDecimal(input.substring(start, position));
            return negative ? value.negate() : value;
        }

        void skipSpaces() {
            while (!isAtEnd() && Character.isWhitespace(input.charAt(position))) {
                position++;
            }
        }

        private boolean match(char expected) {
            if (!isAtEnd() && input.charAt(position) == expected) {
                position++;
                return true;
            }
            return false;
        }

        boolean isAtEnd() {
            return position >= input.length();
        }
    }
}
