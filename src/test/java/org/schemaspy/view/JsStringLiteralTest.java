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

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JsStringLiteralTest {

    @Test
    void plainTextIsUnchanged() {
        assertThat(new JsStringLiteral("CERTIF_STATUT 42").value()).isEqualTo("CERTIF_STATUT 42");
    }

    @Test
    void nullBecomesEmpty() {
        assertThat(new JsStringLiteral(null).value()).isEmpty();
    }

    /** Oracle returns DATA_DEFAULT such as '' followed by line breaks: the observed real-world failure. */
    @Test
    void trailingLineBreaksFromOracleDefaultsAreEscaped() {
        assertThat(new JsStringLiteral("''\n\n").value()).isEqualTo("\\'\\'\\n\\n");
        assertThat(new JsStringLiteral("0\n").value()).isEqualTo("0\\n");
        assertThat(new JsStringLiteral("a\r\nb").value()).isEqualTo("a\\r\\nb");
    }

    @Test
    void quotesAndBackslashesAreEscaped() {
        assertThat(new JsStringLiteral("say \"hi\" \\ it's").value()).isEqualTo("say \\\"hi\\\" \\\\ it\\'s");
    }

    @Test
    void scriptClosingSequenceIsDefused() {
        assertThat(new JsStringLiteral("</script><b>").value()).isEqualTo("<\\/script><b>");
    }

    @Test
    void lessThanNotFollowedBySlashIsKept() {
        assertThat(new JsStringLiteral("a < b <i>").value()).isEqualTo("a < b <i>");
    }

    @Test
    void jsLineTerminatorsAndControlCharactersAreEscaped() {
        assertThat(new JsStringLiteral("a b c").value()).isEqualTo("a\\u2028b\\u2029c");
        assertThat(new JsStringLiteral("t\tb\bf\f").value()).isEqualTo("t\\tb\\bf\\f");
        assertThat(new JsStringLiteral("x\u0001y").value()).isEqualTo("x\\u0001y");
    }

    @Test
    void htmlMarkupIsPreservedForTheBrowserToRender() {
        assertThat(new JsStringLiteral("<i class='icon'></i>name").value()).isEqualTo("<i class=\\'icon\\'><\\/i>name");
    }

    @Test
    void accentedAndNonAsciiTextIsKept() {
        assertThat(new JsStringLiteral("Numéro d'état √").value()).isEqualTo("Numéro d\\'état √");
    }
}
