package id.azzura.test.xml;

import android.util.JsonReader;
import android.util.JsonToken;
import android.util.JsonWriter;
import android.util.MalformedJsonException;
import java.io.EOFException;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.Random;

/** JSON that is read and written piece by piece. */
class Stream {
    static final String MESSAGES = "[{\"id\": 912345678901, \"text\": \"How do I read a JSON stream in Java?\", \"geo\": null, \"user\": {\"name\": \"json_newb\", \"followers_count\": 41}}, {\"id\": 2, \"text\": \"\\u00e9\\n\\\"q\\\" \\/ \\\\\", \"geo\": [50.454722, -104.606667], \"user\": {\"name\": \"jesse\", \"followers_count\": 2, \"more\": [1, {\"a\": [2]}]}}]";

    static void run(Checks c) {
        c.part("messages", () -> {
            // As the documentation of JsonReader shows it.
            JsonReader r = new JsonReader(new StringReader(MESSAGES));
            StringBuilder b = new StringBuilder();
            r.beginArray();
            while (r.hasNext()) {
                r.beginObject();
                while (r.hasNext()) {
                    String name = r.nextName();
                    if (name.equals("id")) b.append(r.nextLong()); else if (name.equals("text")) b.append(r.nextString());
                    else if (name.equals("geo") && r.peek() != JsonToken.NULL) { r.beginArray(); while (r.hasNext()) b.append(' ').append(r.nextDouble()); r.endArray(); }
                    else if (name.equals("user")) { r.beginObject(); while (r.hasNext()) { String n = r.nextName(); if (n.equals("name")) b.append(' ').append(r.nextString()); else if (n.equals("followers_count")) b.append(r.nextInt()); else r.skipValue(); } r.endObject(); }
                    else r.skipValue();
                }
                r.endObject();
                b.append(';');
            }
            r.endArray();
            c.eq("end", JsonToken.END_DOCUMENT, r.peek());
            r.close();
            c.eq("messages", "912345678901How do I read a JSON stream in Java? json_newb41;2\u00e9\n\"q\" / \\ 50.454722 -104.606667 jesse2;", b.toString());
        });
        c.part("numbers", () -> {
            c.eq("int", 5, one("[5.0]").nextInt());
            c.eq("int from text", 5, one("[\"5\"]").nextInt());
            c.eq("long", Long.MIN_VALUE, one("[-9223372036854775808]").nextLong());
            c.eq("double", 1.5e300, one("[1.5E+300]").nextDouble());
            c.eq("as text", "1.50", one("[1.50]").nextString());
            c.refuses("not an int", "NumberFormatException", () -> one("[5.5]").nextInt());
            c.refuses("too large", "NumberFormatException", () -> one("[5000000000]").nextInt());
            c.refuses("infinite", "MalformedJsonException", () -> one("[NaN]").nextDouble());
        });
        c.part("mistakes", () -> {
            c.refuses("not what is asked for", "IllegalStateException", () -> one("[1]").nextBoolean());
            c.refuses("not an object", "IllegalStateException", () -> { one("[1]").beginObject(); return 0; });
            c.refuses("no end", "EOFException", () -> { JsonReader r = one("[1"); r.nextInt(); r.endArray(); return 0; });
            c.refuses("no value", "MalformedJsonException", () -> { JsonReader r = one("[{\"a\" 1}]"); r.beginObject(); r.nextName(); return r.nextInt(); });
            c.refuses("closed", "IllegalStateException", () -> { JsonReader r = one("[1]"); r.close(); return r.nextInt(); });
            c.eq("kind", true, new MalformedJsonException("x") instanceof IOException);
        });
        c.part("lenient", () -> {
            JsonReader r = new JsonReader(new StringReader(")]}'\n// comment\n{a:'b'; \"c\"=>x, # more\n d : [1;2,,], }"));
            r.setLenient(true);
            c.eq("is", true, r.isLenient());
            r = new JsonReader(new StringReader("// comment\n{a:'b'; \"c\"=>x /* in */, # more\n d : [1;2]} tail"));
            r.setLenient(true);
            StringBuilder b = new StringBuilder();
            r.beginObject();
            b.append(r.nextName()).append(r.nextString()).append(r.nextName()).append(r.nextString()).append(r.nextName());
            r.beginArray();
            b.append(r.nextInt()).append(r.nextInt()).append(r.hasNext());
            r.endArray();
            r.endObject();
            c.eq("lenient", "abcxd12falsetail", b + r.nextString());
        });
        c.part("written", () -> {
            StringWriter w = new StringWriter();
            JsonWriter j = new JsonWriter(w);
            j.setIndent("  ");
            j.beginObject().name("a").value(1).name("b").value("x\"\\\n\t\u0001\u2028</a>'").name("c").nullValue().name("d").beginArray().value(true).value(1.5).value((Number) null).endArray().name("e").beginObject().endObject().endObject();
            j.close();
            c.eq("written", "{\n  \"a\": 1,\n  \"b\": \"x\\\"\\\\\\n\\t\\u0001\\u2028</a>'\",\n  \"c\": null,\n  \"d\": [\n    true,\n    1.5,\n    null\n  ],\n  \"e\": {}\n}", w.toString());
            c.refuses("a value without a name", "IllegalStateException", () -> new JsonWriter(new StringWriter()).beginObject().value(1));
            c.refuses("not closed", "IOException", () -> { JsonWriter n = new JsonWriter(new StringWriter()); n.beginArray(); n.close(); return 0; });
            c.refuses("not a number", "IllegalArgumentException", () -> new JsonWriter(new StringWriter()).beginArray().value(Double.NaN));
        });
        c.part("like Gson", () -> {
            for (int seed = 0; seed < 3000; seed++) {
                Random r = new Random(seed);
                StringBuilder b = new StringBuilder();
                value(r, b, 0);
                String s = b.toString();
                if (seed % 2 == 0) { int i = r.nextInt(s.length()); s = s.substring(0, i) + "[]{},:\"' 0a\\-.".charAt(r.nextInt(14)) + s.substring(r.nextBoolean() ? i : i + 1); }
                boolean lenient = seed % 3 == 0;
                if (odd(s)) continue;
                String want = gson(s, lenient), got = ours(s, lenient);
                if (!want.equals(got)) { c.eq("text " + seed + " " + lenient + " " + s, want, got); if (c.wrong.length() > 20000) break; }
            }
        });
        c.part("a large one", () -> {
            StringWriter w = new StringWriter();
            JsonWriter j = new JsonWriter(w);
            j.beginArray();
            for (int i = 0; w.getBuffer().length() < 1_000_000; i++) j.beginObject().name("id").value(i).name("name").value("Name of " + i).name("price").value(i / 4.0).name("tags").beginArray().value("a").value("b").endArray().endObject();
            j.endArray().close();
            String s = w.toString();
            long start = System.nanoTime();
            JsonReader r = new JsonReader(new StringReader(s));
            long sum = 0;
            r.beginArray();
            while (r.hasNext()) { r.beginObject(); while (r.hasNext()) if (r.nextName().equals("id")) sum += r.nextInt(); else r.skipValue(); r.endObject(); }
            r.endArray();
            System.out.println("read " + s.length() + " characters of JSON in " + (System.nanoTime() - start) / 1_000_000 + " ms");
            c.eq("sum", true, sum > 0);
        });
    }
    private static JsonReader one(String s) throws IOException { JsonReader r = new JsonReader(new StringReader(s)); r.beginArray(); return r; }

    /** Android takes a backslash before any letter, and numbers like 1. too; Gson does not. */
    private static boolean odd(String s) {
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == '\\' && ++i < s.length() && "\"\\/bfnrtu'\n".indexOf(s.charAt(i)) < 0) return true;
        return s.matches("(?s).*[0-9][.](?![0-9]).*");
    }
    private static void value(Random r, StringBuilder b, int depth) {
        switch (depth == 0 ? r.nextInt(2) : depth > 4 ? 2 + r.nextInt(6) : r.nextInt(8)) {
            case 0: b.append('['); for (int i = r.nextInt(4); i > 0; i--) { value(r, b, depth + 1); if (i > 1) b.append(r.nextInt(5) == 0 ? " , " : ","); } b.append(']'); break;
            case 1: b.append('{'); for (int i = r.nextInt(4); i > 0; i--) { text(r, b); b.append(r.nextInt(5) == 0 ? " :\n" : ":"); value(r, b, depth + 1); if (i > 1) b.append(','); } b.append('}'); break;
            case 2: b.append(new String[] {"true", "false", "null", "TRUE", "nul"}[r.nextInt(r.nextInt(6) == 0 ? 5 : 3)]); break;
            case 3: b.append(r.nextInt(2000) - 1000); break;
            case 4: b.append(new String[] {"0", "-0", "1.5", "1e5", "-1.25E-7", "01", "1.", "9223372036854775807", "9223372036854775808", "123456789012345678901234567890", "+1", ".5"}[r.nextInt(r.nextInt(4) == 0 ? 12 : 5)]); break;
            default: text(r, b);
        }
    }
    private static void text(Random r, StringBuilder b) { b.append('"'); for (int i = r.nextInt(4); i > 0; i--) b.append(new String[] {"a", "text", " ", "\\n", "\\\"", "\\\\", "\\u0041", "\u00e9", "\ud83d\ude00", "\\/", "'", "\\u20AC", "{", "]", "\\t"}[r.nextInt(15)]); b.append('"'); }

    private static String ours(String s, boolean lenient) {
        StringBuilder b = new StringBuilder();
        try (JsonReader r = new JsonReader(new StringReader(s))) {
            r.setLenient(lenient);
            while (true) {
                JsonToken t = r.peek();
                b.append(t).append(' ');
                switch (t) {
                    case BEGIN_ARRAY: r.beginArray(); break; case END_ARRAY: r.endArray(); break; case BEGIN_OBJECT: r.beginObject(); break; case END_OBJECT: r.endObject(); break;
                    case NAME: b.append(r.nextName()).append(' '); break; case BOOLEAN: b.append(r.nextBoolean()).append(' '); break; case NULL: r.nextNull(); break;
                    case END_DOCUMENT: return b.toString();
                    default: b.append(r.nextString()).append(' ');
                }
            }
        } catch (EOFException e) { return "too short"; } catch (IOException | NumberFormatException e) { return "malformed"; }
    }
    private static String gson(String s, boolean lenient) {
        StringBuilder b = new StringBuilder();
        try (com.google.gson.stream.JsonReader r = new com.google.gson.stream.JsonReader(new StringReader(s))) {
            r.setLenient(lenient);
            while (true) {
                com.google.gson.stream.JsonToken t = r.peek();
                b.append(t).append(' ');
                switch (t) {
                    case BEGIN_ARRAY: r.beginArray(); break; case END_ARRAY: r.endArray(); break; case BEGIN_OBJECT: r.beginObject(); break; case END_OBJECT: r.endObject(); break;
                    case NAME: b.append(r.nextName()).append(' '); break; case BOOLEAN: b.append(r.nextBoolean()).append(' '); break; case NULL: r.nextNull(); break;
                    case END_DOCUMENT: return b.toString();
                    default: b.append(r.nextString()).append(' ');
                }
            }
        } catch (EOFException e) { return "too short"; } catch (IOException | NumberFormatException e) { return "malformed"; }
    }
}
