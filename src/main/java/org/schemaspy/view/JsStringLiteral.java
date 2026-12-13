/*
 * Copyright (C) 2026 Ma-Moulinette fork contributors
 *
 * This file is part of SchemaSpy.
 *
 * SchemaSpy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SchemaSpy is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with SchemaSpy. If not, see <http://www.gnu.org/licenses/>.
 */
package org.schemaspy.view;

/**
 * Escapes text so it can sit inside a double-quoted JavaScript string literal
 * that is embedded in an HTML {@code <script>} block.
 *
 * Database metadata is free text: Oracle returns column defaults such as
 * {@code ''} followed by a newline, comments contain quotes, and so on. A raw
 * line break (or an unescaped quote) inside a JavaScript string is a syntax
 * error, which silently empties the whole DataTables page that uses the data.
 */
public final class JsStringLiteral {

    private final String text;

    public JsStringLiteral(String text) {
        this.text = text == null ? "" : text;
    }

    public String value() {
        StringBuilder escaped = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '\\':
                    escaped.append("\\\\");
                    break;
                case '"':
                    escaped.append("\\\"");
                    break;
                case '\'':
                    escaped.append("\\'");
                    break;
                case '\n':
                    escaped.append("\\n");
                    break;
                case '\r':
                    escaped.append("\\r");
                    break;
                case '\t':
                    escaped.append("\\t");
                    break;
                case '\b':
                    escaped.append("\\b");
                    break;
                case '\f':
                    escaped.append("\\f");
                    break;
                case ' ':
                    escaped.append("\\u2028");
                    break;
                case ' ':
                    escaped.append("\\u2029");
                    break;
                case '<':
                    // "</script>" would end the enclosing script block: emit "<\/"
                    if (i + 1 < text.length() && text.charAt(i + 1) == '/') {
                        escaped.append("<\\");
                    } else {
                        escaped.append(c);
                    }
                    break;
                default:
                    if (c < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) c));
                    } else {
                        escaped.append(c);
                    }
            }
        }
        return escaped.toString();
    }
}
