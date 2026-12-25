package same;

import java.io.*;
import java.nio.*;
import java.text.*;
import java.util.*;
import java.util.logging.*;
import java.util.logging.Formatter;
import java.util.stream.*;

/** Small classes of java.util, java.text, java.sql and java.util.logging. */
class Basics {
    static void run(Out o) throws Exception {
        uuids(o); bits(o); tokens(o); properties(o); dates(o); logging(o); walks(o); others(o);
    }
    static void uuids(Out o) throws Exception {
        for (String s : new String[] {"123e4567-e89b-12d3-a456-426614174000", "00000000-0000-0000-0000-000000000001", "FFFFFFFF-FFFF-4FFF-BFFF-FFFFFFFFFFFF", "1-2-3-4-5"}) {
            UUID u = UUID.fromString(s);
            o.p(s, u + " " + u.version() + " " + u.variant() + " " + u.hashCode() + " " + u.getMostSignificantBits() + " " + u.getLeastSignificantBits() + " " + u.equals(UUID.fromString(u.toString())) + " " + u.compareTo(new UUID(0, 9)));
            o.t("time", () -> u.timestamp() + " " + u.clockSequence() + " " + u.node());
        }
        for (String s : new String[] {"", "x", "1-2-3-4", "1-2-3-4-g", "1-2-3-4-5-6"}) { boolean bad = false; try { UUID.fromString(s); } catch (IllegalArgumentException e) { bad = true; } o.p("bad " + s, bad); }
        o.p("from name", UUID.nameUUIDFromBytes("azzroid".getBytes("UTF-8")));
        UUID r = UUID.randomUUID();
        o.p("random", r.version() + " " + r.variant() + " " + r.toString().length() + " " + r.equals(UUID.randomUUID()) + " " + new HashSet<>(Arrays.asList(r, UUID.fromString(r.toString()))).size());
    }
    static void bits(Out o) throws Exception {
        BitSet s = new BitSet(), t = new BitSet(10);
        for (int i : new int[] {0, 1, 63, 64, 65, 200}) s.set(i);
        t.set(60, 70); t.flip(62, 66); t.clear(68); t.set(3, true); t.set(4, 6, true); t.set(5, false);
        o.p("sets", s + " " + t + " " + s.cardinality() + " " + s.length() + " " + s.size() + " " + t.size() + " " + s.hashCode() + " " + t.hashCode());
        o.p("next", s.nextSetBit(2) + " " + s.nextSetBit(201) + " " + s.nextClearBit(0) + " " + s.nextClearBit(63) + " " + s.previousSetBit(199) + " " + s.previousSetBit(-1) + " " + s.previousClearBit(65) + " " + s.previousClearBit(500) + " " + s.previousSetBit(5000));
        o.p("words", Arrays.toString(s.toLongArray()) + " " + Arrays.toString(t.toByteArray()) + " " + BitSet.valueOf(s.toLongArray()).equals(s) + " " + BitSet.valueOf(t.toByteArray()) + " " + BitSet.valueOf(ByteBuffer.wrap(new byte[] {1, 2, 3}, 1, 2)));
        BitSet a = (BitSet) s.clone(), b = (BitSet) s.clone(), c = (BitSet) s.clone(), d = (BitSet) s.clone();
        a.and(t); b.or(t); c.xor(t); d.andNot(t);
        o.p("logic", a + " " + b + " " + c + " " + d + " " + s.intersects(t) + " " + a.intersects(d) + " " + s.get(60, 210) + " " + s.get(64) + s.get(66) + " " + s.stream().sum());
        o.p("empty", new BitSet().isEmpty() + " " + new BitSet() + " " + new BitSet().hashCode() + " " + new BitSet(0).size() + " " + new BitSet().equals(new BitSet(500)));
        o.t("minus", () -> { s.set(-1); return 0; });
        o.t("backwards", () -> { s.set(5, 2); return 0; });
        o.t("negative size", () -> new BitSet(-1));
        int n = 0; Random r = new Random(5); BitSet big = new BitSet(); TreeSet<Integer> same = new TreeSet<>();
        for (int i = 0; i < 3000; i++) { int x = r.nextInt(700), y = x + r.nextInt(80); switch (r.nextInt(4)) { case 0: big.set(x, y); for (int k = x; k < y; k++) same.add(k); break; case 1: big.clear(x, y); for (int k = x; k < y; k++) same.remove(k); break; case 2: big.flip(x); if (!same.remove(x)) same.add(x); break; default: if (big.nextSetBit(x) != (same.ceiling(x) == null ? -1 : same.ceiling(x)) || big.previousSetBit(x) != (same.floor(x) == null ? -1 : same.floor(x))) n++; } }
        o.p("like a set", n + " " + big.cardinality() + " " + (big.cardinality() == same.size()) + " " + big.toString().equals(same.toString().replace('[', '{').replace(']', '}')));
    }
    static void tokens(Out o) {
        for (String s : new String[] {"a b  c", "", " x ", "a,b;c", ",,"}) for (int k = 0; k < 3; k++) {
            StringTokenizer t = k == 0 ? new StringTokenizer(s) : new StringTokenizer(s, ",; ", k == 2);
            StringBuilder b = new StringBuilder().append(t.countTokens());
            while (t.hasMoreTokens()) b.append('[').append(t.nextToken()).append(']').append(t.countTokens());
            o.p("tokens " + k, b);
        }
        StringTokenizer t = new StringTokenizer("k=v;w");
        o.p("changing", t.nextToken("=") + t.nextToken(";") + t.hasMoreElements() + t.nextElement() + t.hasMoreTokens());
        o.t("none left", t::nextToken);
        StringJoiner j = new StringJoiner(", ", "{", "}");
        o.p("joiner", j + " " + j.length() + " " + j.setEmptyValue("none") + " " + j.length() + " " + j.add("a").add(null) + " " + j.length() + " " + j.merge(new StringJoiner("-").add("x").add("y")) + " " + new StringJoiner("/").merge(new StringJoiner("-")).add("q"));
    }
    static void properties(Out o) throws Exception {
        Properties p = new Properties();
        p.load(new StringReader("# comment\n! another\n\n a = 1\nb:two words  \nc three\\\n   lines\\\\\nd\ne=\nf\\ g\\=h = x\\u0041\\ty\nlong key\nspace   :   v\nlast=\\"));
        for (String k : new TreeSet<>(p.stringPropertyNames())) o.p("[" + k + "]", "[" + p.getProperty(k).replace("\t", "<tab>") + "]");
        Properties d = new Properties(p);
        d.setProperty("a", "other");
        d.put("n", 5);
        o.p("defaults", d.getProperty("a") + " " + d.getProperty("b") + " " + d.getProperty("no") + " " + d.getProperty("no", "x") + " " + d.getProperty("n") + " " + d.get("b") + " " + d.size() + " " + new TreeSet<>(d.stringPropertyNames()));
        Properties q = new Properties();
        q.setProperty(" key=1 ", " v:#!\u20ac\n\\ ");
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        q.store(b, "first\nsecond");
        String s = b.toString("ISO-8859-1");
        o.p("stored", s.replaceAll("#[A-Z][a-z]+ [A-Z][a-z]+ \\d.*", "#date"));
        Properties r = new Properties();
        r.load(new ByteArrayInputStream(b.toByteArray()));
        o.p("back", r.equals(q) + " " + r);
        StringWriter w = new StringWriter();
        q.store(w, null);
        o.p("written", w.toString().replaceAll("#[A-Z][a-z]+ [A-Z][a-z]+ \\d.*", "#date"));
        o.t("bad escape", () -> { new Properties().load(new StringReader("a=\\u12")); return 0; });
        o.t("null value", () -> new Properties().setProperty("a", null));
    }
    static void dates(Out o) throws Exception {
        SimpleDateFormat f = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        ParsePosition at = new ParsePosition(0);
        o.p("http date", f.parse("Sun, 06 Nov 1994 08:49:37 GMT", at).getTime() + " " + at.getIndex() + " " + at.getErrorIndex() + " " + at);
        ParsePosition bad = new ParsePosition(0);
        o.p("not a date", f.parse("Sun, 06 Xyz 1994 08:49:37 GMT", bad) + " " + bad.getIndex());
        ParsePosition from = new ParsePosition(5);
        o.p("from", new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse("date 2024-02-29, and more", from).getTime() + " " + from.getIndex());
        SimpleDateFormat strict = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        o.p("lenient", strict.isLenient() + " " + strict.parse("2023-02-30 25:61").getTime());
        strict.setLenient(false);
        for (String s : new String[] {"2023-02-30 10:00", "2023-13-01 10:00", "2023-12-31 10:60", "2024-02-29 23:59"}) o.t("strict " + s, () -> strict.parse(s).getTime());
        Date d = new Date(100, 1, 29, 13, 45, 6);
        o.p("date", d.getTime() + " " + d.getYear() + " " + d.getMonth() + " " + d.getDate() + " " + d.getDay() + " " + d.getHours() + ":" + d.getMinutes() + ":" + d.getSeconds() + " " + d.getTimezoneOffset() + " " + d.toString().replace("UTC", "GMT") + " " + d.toGMTString() + " " + d.toInstant());
        d.setHours(1); d.setMinutes(2); d.setSeconds(3); d.setMonth(4); d.setDate(5); d.setYear(99);
        o.p("set", d.toString().replace("UTC", "GMT") + " " + Date.UTC(99, 4, 5, 1, 2, 3) + " " + Date.parse("Sat, 12 Aug 1995 13:30:00 GMT") + " " + new Date("12 Aug 1995 13:30:00").getTime());
        o.p("instant", Date.from(java.time.Instant.ofEpochMilli(1234567890123L)).getTime());
        java.sql.Timestamp t = java.sql.Timestamp.valueOf("2024-02-29 12:34:56.789012");
        o.p("timestamp", t + " " + t.getTime() + " " + t.getNanos() + " " + new java.sql.Timestamp(-1) + " " + new java.sql.Timestamp(-1).getNanos() + " " + t.equals(new java.sql.Timestamp(t.getTime())) + " " + t.after(new java.sql.Timestamp(t.getTime())) + " " + t.compareTo(new Date(t.getTime() + 1)));
        o.t("bad timestamp", () -> java.sql.Timestamp.valueOf("2024-02-29"));
        o.p("sql", java.sql.Date.valueOf("2024-02-29") + " " + java.sql.Date.valueOf("2024-02-29").getTime() + " " + new java.sql.Date(0) + " " + java.sql.Time.valueOf("23:59:01") + " " + java.sql.Time.valueOf("23:59:01").getTime() + " " + new java.sql.Time(3600000));
        DateFormatSymbols y = new DateFormatSymbols(Locale.US);
        o.p("symbols", Arrays.toString(y.getMonths()) + Arrays.toString(y.getShortMonths()) + Arrays.toString(y.getWeekdays()) + Arrays.toString(y.getShortWeekdays()) + Arrays.toString(y.getAmPmStrings()));
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
        c.setTimeInMillis(1709164800000L);
        c.roll(Calendar.DAY_OF_MONTH, 1); o.p("roll", c.getTimeInMillis()); c.roll(Calendar.MONTH, false); o.p("roll back", c.getTimeInMillis()); o.p("calendar", c.toInstant() + " " + c.getMinimum(Calendar.DAY_OF_MONTH) + " " + c.getLeastMaximum(Calendar.DAY_OF_MONTH));
    }
    static void logging(Out o) throws Exception {
        Logger a = Logger.getLogger("same.a"), b = Logger.getLogger("same.a.b.c");
        List<String> got = new ArrayList<>();
        Handler h = new Handler() {
            @Override public void publish(LogRecord r) { if (isLoggable(r)) got.add(r.getLevel() + "/" + r.getLoggerName() + "/" + new SimpleFormatter().formatMessage(r) + "/" + r.getThrown()); }
            @Override public void flush() { got.add("flush"); }
            @Override public void close() { got.add("close"); }
        };
        a.setUseParentHandlers(false);
        a.addHandler(h);
        o.p("parents", b.getParent().getName() + " " + (a.getParent() == Logger.getLogger("")) + " " + b.getLevel() + " " + b.isLoggable(Level.INFO) + b.isLoggable(Level.FINE) + " " + Logger.getLogger("same.a").equals(a));
        Logger between = Logger.getLogger("same.a.b");
        o.p("between", b.getParent().getName() + " " + between.getParent().getName());
        b.info("hello"); b.fine("quiet"); a.setLevel(Level.FINE); b.fine("now"); b.log(Level.WARNING, "{0} and {1}", new Object[] {"x", 5}); b.log(Level.SEVERE, "bad", new IOException("why")); b.log(Level.INFO, "one {0}", 7); b.config(() -> "lazy"); b.finest(() -> { throw new RuntimeException("must not run"); });
        h.setLevel(Level.SEVERE); b.info("not here"); h.setLevel(Level.ALL); h.setFilter(r -> !r.getMessage().contains("secret")); b.info("a secret"); b.setFilter(r -> false); b.severe("nothing"); b.setFilter(null); a.setLevel(Level.OFF); b.severe("off"); a.setLevel(null); b.entering("C", "m"); a.setLevel(Level.ALL); b.entering("C", "m", 1); b.exiting("C", "m"); b.throwing("C", "m", new Error("e"));
        a.removeHandler(h);
        b.severe("gone");
        for (String s : got) o.p("log", s);
        o.p("levels", Level.parse("WARNING") + " " + Level.parse("800") + " " + Level.parse("801").intValue() + " " + Level.FINER.intValue() + " " + Level.OFF.intValue());
        o.t("no level", () -> Level.parse("LOUD"));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        StreamHandler s = new StreamHandler(out, new Formatter() { @Override public String format(LogRecord r) { return r.getLevel() + " " + r.getMessage() + ";"; } @Override public String getHead(Handler x) { return "<"; } @Override public String getTail(Handler x) { return ">"; } });
        s.publish(new LogRecord(Level.INFO, "1")); s.publish(new LogRecord(Level.FINE, "2")); s.publish(new LogRecord(Level.SEVERE, "3")); s.close(); s.publish(new LogRecord(Level.SEVERE, "4"));
        o.p("stream", out);
    }
    static void walks(Out o) {
        Iterable<Integer> it = () -> Arrays.asList(1, 2, 3, 4).iterator();
        o.p("stream of iterable", StreamSupport.stream(it.spliterator(), false).map(x -> x * x).collect(Collectors.toList()));
        Spliterator<String> s = Spliterators.spliterator(new Object[] {"a", "b", "c", "d", "e"}, 0);
        StringBuilder b = new StringBuilder();
        Spliterator<String> half = s.trySplit();
        half.forEachRemaining(b::append); b.append('|'); s.tryAdvance(b::append); b.append(s.estimateSize()); s.forEachRemaining(b::append); b.append(s.tryAdvance(b::append));
        o.p("split", b);
        Iterator<Object> w = Spliterators.iterator(Spliterators.spliteratorUnknownSize(Arrays.asList(1, null, 3).iterator(), 0));
        o.p("back to iterator", w.next() + " " + w.hasNext() + w.next() + w.next() + w.hasNext());
        o.t("end", w::next);
    }
    static void others(Out o) throws Exception {
        List<Integer> l = new ArrayList<>(Arrays.asList(1, 2, 3, 4, 5, 2));
        Collections.rotate(l, 2); o.p("rotated", l); Collections.rotate(l, -9); o.p("back", l); o.p("replaced", Collections.replaceAll(l, 2, 9) + " " + l + " " + Collections.disjoint(l, Arrays.asList(7, 8)) + Collections.disjoint(l, Arrays.asList(7, 9)) + " " + Collections.indexOfSubList(l, Arrays.asList(3, 4)) + " " + Collections.lastIndexOfSubList(l, Arrays.asList(8)));
        o.p("objects", Objects.compare("a", "b", Comparator.reverseOrder()) + " " + Objects.deepEquals(new int[][] {{1}}, new int[][] {{1}}) + " " + Objects.checkFromToIndex(1, 2, 3) + " " + Objects.checkFromIndexSize(1, 2, 3));
        o.t("range", () -> Objects.checkFromToIndex(2, 5, 3)); o.t("size", () -> Objects.checkFromIndexSize(2, 2, 3));
        o.p("arrays", Arrays.mismatch(new byte[] {1, 2, 3}, new byte[] {1, 2}) + " " + Arrays.mismatch(new int[] {1, 2}, new int[] {1, 2}) + " " + Arrays.compare(new byte[] {-1}, new byte[] {1}) + " " + Arrays.compareUnsigned(new byte[] {-1}, new byte[] {1}) + " " + Arrays.mismatch(new Object[] {"a", null}, new Object[] {"a", "b"}));
        o.p("enums", EnumSet.range(Colour.GREEN, Colour.BLACK) + " " + EnumSet.complementOf(EnumSet.range(Colour.RED, Colour.GREEN)));
        EnumSet<Colour> es = EnumSet.of(Colour.WHITE, Colour.RED, Colour.BLUE);
        o.p("enum set", es + " " + es.contains(Colour.RED) + es.contains(null) + es.contains("RED") + " " + es.remove(Colour.RED) + es.remove(Colour.RED) + es.add(Colour.GREEN) + es.add(Colour.GREEN) + " " + es + " " + es.size() + " " + es.equals(new HashSet<>(es)) + " " + EnumSet.noneOf(Colour.class) + " " + EnumSet.copyOf(Arrays.asList(Colour.BLACK, Colour.RED)) + " " + es.clone().equals(es) + " " + es.containsAll(EnumSet.of(Colour.GREEN)) + " " + (es.hashCode() == new HashSet<>(es).hashCode()));
        es.removeIf(x -> x == Colour.BLUE); es.retainAll(EnumSet.of(Colour.WHITE)); o.p("less", es + " " + EnumSet.allOf(Colour.class).removeAll(es) + " " + Arrays.toString(es.toArray(new Colour[0])));
        o.t("empty copy", () -> EnumSet.copyOf(new ArrayList<Colour>())); o.e("null in it", () -> { es.add(null); return 0; });
        EnumMap<Colour, String> em = new EnumMap<>(Colour.class);
        em.put(Colour.BLUE, "b"); em.put(Colour.RED, null); em.put(Colour.WHITE, "w"); em.put(Colour.BLUE, "bb");
        for (Map.Entry<Colour, String> x : em.entrySet()) if (x.getKey() == Colour.WHITE) x.setValue("ww");
        o.p("enum map", em + " " + em.size() + " " + em.containsKey(Colour.RED) + em.containsKey(Colour.GREEN) + em.containsValue(null) + em.containsValue("bb") + " " + em.get(Colour.GREEN) + " " + em.remove(Colour.RED) + " " + em.keySet() + " " + em.values() + " " + em.equals(new HashMap<>(em)) + " " + new EnumMap<>(em).equals(em) + " " + em.getOrDefault(Colour.BLACK, "none"));
        em.keySet().remove(Colour.BLUE); em.merge(Colour.WHITE, "!", String::concat); em.computeIfAbsent(Colour.GREEN, k -> "new " + k); em.putIfAbsent(Colour.GREEN, "no"); o.p("changed", em); em.entrySet().removeIf(x -> x.getKey() == Colour.WHITE); em.values().clear(); o.p("cleared", em + " " + em.isEmpty());
        ArrayDeque<String> d = new ArrayDeque<>(Arrays.asList("a", "b", "a", "c", "a", "d"));
        o.p("deque", d.removeLastOccurrence("a") + " " + d + " " + d.removeFirstOccurrence("a") + " " + d + " " + d.removeLastOccurrence("z"));
        Vector<Integer> v = new Vector<>(Arrays.asList(1, 2, 3)); v.setSize(5); v.insertElementAt(9, 1); v.setElementAt(8, 0); v.removeElement(2); Integer[] a = new Integer[6]; v.copyInto(a);
        o.p("vector", v + " " + Arrays.toString(a));
        Formatter1.run(o);
        Currency c = Currency.getInstance("USD");
        o.p("currency", c + " " + c.getDefaultFractionDigits() + " " + c.getNumericCode() + " " + c.getDisplayName(Locale.US) + " " + c.getSymbol(Locale.US) + " " + Currency.getInstance(Locale.JAPAN) + " " + Currency.getInstance("JPY").getDefaultFractionDigits() + " " + Currency.getInstance("KWD").getDefaultFractionDigits() + " " + Currency.getInstance("EUR").getSymbol(Locale.US) + " " + (Currency.getInstance("IDR") == Currency.getInstance("IDR")));
        o.p("events", new EventObject("me").getSource());
        o.t("no source", () -> new EventObject(null));
        o.t("no bundle", () -> { try { ResourceBundle.getBundle("same.Nothing"); return "found"; } catch (MissingResourceException x) { return x.getClass(); } });
        ResourceBundle r = new PropertyResourceBundle(new StringReader("hello=Halo\nbye=Dah"));
        o.p("bundle", r.getString("hello") + " " + new TreeSet<>(r.keySet()) + " " + r.containsKey("x"));
        o.t("no text", () -> r.getString("x"));
    }
    enum Colour { RED, GREEN, BLUE, BLACK, WHITE }
    static class Formatter1 {
        static void run(Out o) {
            java.util.Formatter f = new java.util.Formatter(new StringBuilder("="), Locale.US);
            f.format("%05d|%-6s|%.2f", 42, "ab", 3.14159).format(" %x", 255);
            o.p("formatter", f + " " + f.locale() + " " + (f.out() instanceof StringBuilder));
            f.close();
            o.t("closed", () -> f.format("x"));
        }
    }
}
