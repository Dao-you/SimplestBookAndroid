package com.github.daoyou.simplestbook;

import android.app.Activity;
import android.text.TextUtils;
import android.widget.Toast;

import com.google.android.material.textfield.TextInputEditText;

final class AmountInputController {
    private AmountInputController() {
    }

    static void bind(Activity activity, TextInputEditText input) {
        bindOperator(activity, input, R.id.amountAdd, "+");
        bindOperator(activity, input, R.id.amountSubtract, "−");
        bindOperator(activity, input, R.id.amountMultiply, "×");
        bindOperator(activity, input, R.id.amountDivide, "÷");
        activity.findViewById(R.id.amountEquals).setOnClickListener(v -> evaluate(activity, input, true));
        input.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && containsOperator(text(input))) {
                evaluate(activity, input, false);
            }
        });
    }

    static int resolve(String expression) {
        return AmountExpression.evaluateToInt(expression.replace('−', '-'));
    }

    private static void bindOperator(Activity activity, TextInputEditText input, int id, String operator) {
        activity.findViewById(id).setOnClickListener(v -> {
            String current = text(input);
            if (TextUtils.isEmpty(current)) {
                if ("−".equals(operator)) {
                    input.setText(operator);
                }
                return;
            }
            char last = current.charAt(current.length() - 1);
            if (isOperator(last)) {
                current = current.substring(0, current.length() - 1);
            }
            String updated = current + operator;
            input.setText(updated);
            input.setSelection(updated.length());
            input.requestFocus();
        });
    }

    private static boolean evaluate(Activity activity, TextInputEditText input, boolean showError) {
        try {
            int result = resolve(text(input));
            input.setText(String.valueOf(result));
            input.setSelection(input.length());
            return true;
        } catch (IllegalArgumentException e) {
            if (showError) {
                Toast.makeText(activity, e.getMessage(), Toast.LENGTH_SHORT).show();
            }
            return false;
        }
    }

    private static String text(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    private static boolean containsOperator(String value) {
        for (int i = 1; i < value.length(); i++) {
            if (isOperator(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isOperator(char value) {
        return value == '+' || value == '-' || value == '−'
                || value == '*' || value == '×' || value == '/' || value == '÷';
    }
}
