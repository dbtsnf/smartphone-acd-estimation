package org.acd.study;

final class StudyOptions {
    static String nextLocale(String language) {
        return "ta".equals(language) ? "en" : "ta";
    }

    static int eyeLabel(String value) {
        return switch (value) {
            case "left" -> R.string.left;
            case "right" -> R.string.right;
            default -> throw new IllegalArgumentException();
        };
    }
}
