package ie.crepdl;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Validates a text string against a CREPDL character repertoire.
 * Compatible with Java 11+.
 */
public class CrepdlValidator {

    public static class Violation {
        public final String character;
        public final int    codePoint;
        public final String hex;
        public final int    offset;
        public final String unicodeName;

        public Violation(String character, int codePoint, String hex,
                         int offset, String unicodeName) {
            this.character   = character;
            this.codePoint   = codePoint;
            this.hex         = hex;
            this.offset      = offset;
            this.unicodeName = unicodeName;
        }
    }

    public List<Violation> validate(String text, Set<Integer> allowed) {
        List<Violation> violations = new ArrayList<>();
        if (text == null || text.isEmpty()) return violations;

        int i = 0;
        int offset = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            if (!allowed.contains(cp)) {
                String charStr = new String(Character.toChars(cp));
                String hex     = "U+" + String.format("%04X", cp);
                violations.add(new Violation(charStr, cp, hex, offset,
                                             describeCodePoint(cp)));
            }
            int charCount = Character.charCount(cp);
            i      += charCount;
            offset += charCount;
        }
        return violations;
    }

    static String describeCodePoint(int cp) {
        // Named control / formatting characters
        if (cp == 0x0000) return "NULL";
        if (cp == 0x0009) return "TAB";
        if (cp == 0x000A) return "LINE FEED";
        if (cp == 0x000D) return "CARRIAGE RETURN";
        if (cp == 0x0020) return "SPACE";
        if (cp == 0x00A0) return "NO-BREAK SPACE";
        if (cp == 0x00AD) return "SOFT HYPHEN";
        if (cp == 0x200B) return "ZERO WIDTH SPACE";
        if (cp == 0x200C) return "ZERO WIDTH NON-JOINER";
        if (cp == 0x200D) return "ZERO WIDTH JOINER";
        if (cp == 0xFEFF) return "BYTE ORDER MARK";
        if (cp == 0x2028) return "LINE SEPARATOR";
        if (cp == 0x2029) return "PARAGRAPH SEPARATOR";

        // Basic Latin
        if (cp >= 0x0041 && cp <= 0x005A)
            return "LATIN CAPITAL LETTER " + (char) cp;
        if (cp >= 0x0061 && cp <= 0x007A)
            return "LATIN SMALL LETTER " + Character.toUpperCase((char) cp);
        if (cp >= 0x0030 && cp <= 0x0039)
            return "DIGIT " + (char) cp;

        // Script blocks
        if (cp >= 0x4E00 && cp <= 0x9FFF)   return "CJK UNIFIED IDEOGRAPH";
        if (cp >= 0xF900 && cp <= 0xFAFF)   return "CJK COMPATIBILITY IDEOGRAPH";
        if (cp >= 0x0600 && cp <= 0x06FF)   return "ARABIC CHARACTER";
        if (cp >= 0x0400 && cp <= 0x04FF)   return "CYRILLIC CHARACTER";
        if (cp >= 0x0370 && cp <= 0x03FF)   return "GREEK CHARACTER";
        if (cp >= 0x0900 && cp <= 0x097F)   return "DEVANAGARI CHARACTER";
        if (cp >= 0x0080 && cp <= 0x00FF)   return "LATIN-1 SUPPLEMENT CHARACTER";
        if (cp >= 0x0100 && cp <= 0x017F)   return "LATIN EXTENDED-A CHARACTER";
        if (cp >= 0x0180 && cp <= 0x024F)   return "LATIN EXTENDED-B CHARACTER";
        if (cp >= 0x1F600 && cp <= 0x1F64F) return "EMOJI - EMOTICONS";
        if (cp >= 0x1F300 && cp <= 0x1F5FF) return "EMOJI - MISC SYMBOLS AND PICTOGRAPHS";
        if (cp >= 0x1F900 && cp <= 0x1FFFF) return "EMOJI / SUPPLEMENTAL SYMBOL";

        // Fall back to Unicode general category (Java 11 compatible if/else)
        int type = Character.getType(cp);
        if (type == Character.UPPERCASE_LETTER)     return "UPPERCASE LETTER";
        if (type == Character.LOWERCASE_LETTER)     return "LOWERCASE LETTER";
        if (type == Character.TITLECASE_LETTER)     return "TITLECASE LETTER";
        if (type == Character.OTHER_LETTER)         return "OTHER LETTER";
        if (type == Character.DECIMAL_DIGIT_NUMBER) return "DECIMAL DIGIT";
        if (type == Character.LETTER_NUMBER)        return "LETTER NUMBER";
        if (type == Character.OTHER_NUMBER)         return "OTHER NUMBER";
        if (type == Character.CURRENCY_SYMBOL)      return "CURRENCY SYMBOL";
        if (type == Character.MATH_SYMBOL)          return "MATH SYMBOL";
        if (type == Character.OTHER_SYMBOL)         return "OTHER SYMBOL";
        if (type == Character.CONNECTOR_PUNCTUATION
         || type == Character.DASH_PUNCTUATION
         || type == Character.START_PUNCTUATION
         || type == Character.END_PUNCTUATION
         || type == Character.OTHER_PUNCTUATION)    return "PUNCTUATION";
        if (type == Character.CONTROL)              return "CONTROL CHARACTER";
        if (type == Character.FORMAT)               return "FORMAT CHARACTER";
        if (type == Character.SURROGATE)            return "SURROGATE";
        if (type == Character.PRIVATE_USE)          return "PRIVATE USE";
        return "UNICODE CHARACTER";
    }
}
