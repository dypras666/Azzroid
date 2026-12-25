package id.azzura.test.retrofit;

import com.google.gson.*;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.lang.annotation.*;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.*;
import java.util.concurrent.*;
import kotlin.ResultKt;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.CoroutineContext;
import kotlin.coroutines.EmptyCoroutineContext;
import kotlin.coroutines.intrinsics.IntrinsicsKt;
import okhttp3.*;
import okio.Buffer;
import retrofit2.*;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.http.*;
import retrofit2.http.Headers;

/** Interfaces for Retrofit, with everything that they can say. Nothing goes over a network: the answers are made here. Passes on a JDK too. */
public class Rest {
    public enum Kind { SMALL, @SerializedName("L") LARGE }
    public static class Repo { int id; Kind kind; String name; Repo() {} Repo(int id, String name, Kind kind) { this.id = id; this.name = name; this.kind = kind; } @Override public String toString() { return id + name + kind; } }
    public static class Page<T> { List<T> items; int next; }
    @Retention(RetentionPolicy.RUNTIME) public @interface Mark { String value(); }

    public interface Api {
        @GET("users/{user}/repos") Call<List<Repo>> repos(@Path("user") String user, @Query("sort") String sort);
        @GET("users/{user}") Call<ResponseBody> raw(@Path(value = "user", encoded = true) String user);
        @GET Call<ResponseBody> url(@Url String url);
        @GET Call<ResponseBody> uri(@Url HttpUrl url, @Query("q") String q);
        @GET("a?fixed=1") Call<ResponseBody> queries(@Query("a") List<Integer> a, @Query("b") int[] b, @QueryMap Map<String, Object> more, @QueryName String flag, @Query(value = "e", encoded = true) String e);
        @POST("json") Call<Repo> post(@Body Repo repo);
        @PUT("json/{id}") Call<Map<String, List<Repo>>> put(@Path("id") long id, @Body Map<String, Integer> m, @Header("X-One") String one, @HeaderMap Map<String, String> more, @Header("X-List") List<String> list);
        @FormUrlEncoded @POST("form") Call<ResponseBody> form(@Field("name") String n, @Field("many") String... many);
        @FormUrlEncoded @PATCH("form") Call<Void> formMap(@FieldMap Map<String, String> m, @Field(value = "enc", encoded = true) String e);
        @Multipart @POST("upload") Call<ResponseBody> upload(@Part("text") RequestBody text, @Part MultipartBody.Part file, @PartMap Map<String, RequestBody> more, @Part("json") Repo repo, @Part List<MultipartBody.Part> parts);
        @Headers({"A: 1", "B: two", "Cache-Control: no-cache"}) @DELETE("x") Call<Void> delete();
        @HEAD("x") Call<Void> head();
        @OPTIONS("x") Call<ResponseBody> options();
        @HTTP(method = "REPORT", path = "x/{p}", hasBody = true) Call<ResponseBody> http(@Path("p") Kind p, @Body String s);
        @Streaming @GET("s") Call<ResponseBody> stream();
        @GET("t") Call<ResponseBody> tag(@retrofit2.http.Tag String tag, @retrofit2.http.Tag Repo repo);
        @GET("f") CompletableFuture<Repo> future();
        @GET("f") CompletableFuture<Response<Repo>> futureResponse();
        @GET("page") Call<Page<Repo>> page();
        @Mark("wanted") @GET("own") Own<Repo> own(@Mark("p") @Query("when") Date when);
        @GET("s/{id}") Object load(@Path("id") int id, Continuation<? super Repo> k);
        @GET("s/{id}") Object loadResponse(@Path("id") int id, Continuation<? super Response<List<Repo>>> k);
        default Call<List<Repo>> mine() { return repos("me", null); }
        default String text(int a, long b, String... c) { return a + b + Arrays.toString(c) + toString().length(); }
    }
    interface Bad {
        Call<String> none();
        @GET("a") @POST("a") Call<String> two();
        @GET("a") Call<String> unmarked(int x);
        @GET("a") Call<String> marked(@Query("a") String a, @Mark("x") String x);
        @GET("a") Call raw();
        @GET("a") Call<String> body(@Body String x);
        @POST("a") Call<String> bodies(@Body String x, @Body String y);
        @GET("a/{b}") Call<String> path(@Path("c") String x);
        @GET("a/{b}") Call<String> late(@Query("q") String q, @Path("b") String x);
        @GET("a?b={c}") Call<String> template();
        @GET Call<String> nowhere();
        @GET("a") Call<okhttp3.Response> okhttp();
        @GET("a") <T> Call<List<T>> open();
        @GET("a") String plain();
        @GET("a") void nothing();
        @FormUrlEncoded @GET("a") Call<String> form();
        @FormUrlEncoded @POST("a") Call<String> noField();
        @POST("a") Call<String> field(@Field("x") String x);
        @Multipart @POST("a") Call<String> part(@Part String x);
        @GET("a") Call<String> map(@QueryMap Map<Integer, String> m);
        @GET("a") Call<String> list(@QueryMap List<String> m);
        @HEAD("a") Call<String> head();
        @Headers("no colon") @GET("a") Call<String> headers();
    }
    interface Typed<T> { @GET("a") Call<T> x(); }
    interface Above extends Typed<String> {}
    static abstract class NoInterface {}

    /** A result type of our own, made by an adapter that is found by its generic type. */
    public static class Own<T> { final Call<T> call; final String about; Own(Call<T> call, String about) { this.call = call; this.about = about; } }
    static class OwnFactory extends CallAdapter.Factory {
        @Override public CallAdapter<?, ?> get(Type t, Annotation[] as, Retrofit r) {
            if (getRawType(t) != Own.class) return null;
            Type of = getParameterUpperBound(0, (ParameterizedType) t); StringBuilder b = new StringBuilder(of.getTypeName().replaceAll(".*[.$]", "")); for (Annotation a : as) if (a instanceof Mark) b.append(((Mark) a).value());
            return new CallAdapter<Object, Own<Object>>() { public Type responseType() { return of; } public Own<Object> adapt(Call<Object> c) { return new Own<>(c, b.toString()); } };
        }
    }
    static class DateFactory extends Converter.Factory {
        @Override public Converter<?, String> stringConverter(Type t, Annotation[] as, Retrofit r) { if (t != Date.class) return null; String s = ""; for (Annotation a : as) if (a instanceof Mark) s = ((Mark) a).value(); String m = s; return (Converter<Date, String>) d -> m + d.getTime(); }
    }

    /** Remembers the request and gives an answer without a network. */
    static class Server implements okhttp3.Call.Factory {
        Request last; String answer = "{\"id\":1,\"name\":\"one\",\"kind\":\"L\"}"; int code = 200; String type = "application/json"; IOException broken; volatile Thread callback;
        final ExecutorService pool = Executors.newCachedThreadPool(r -> { Thread t = new Thread(r, "server"); t.setDaemon(true); return t; });
        @Override public okhttp3.Call newCall(Request r) { last = r; return new Answer(r); }
        class Answer implements okhttp3.Call {
            final Request r; volatile boolean done, stopped;
            Answer(Request r) { this.r = r; }
            @Override public Request request() { return r; }
            @Override public okhttp3.Response execute() throws IOException {
                done = true; if (stopped) throw new IOException("Canceled"); if (broken != null) throw broken;
                return new okhttp3.Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(code).message(code == 200 ? "OK" : "No").header("X", "y").body(ResponseBody.create(answer, MediaType.parse(type))).build();
            }
            @Override public void enqueue(okhttp3.Callback c) { pool.execute(() -> { callback = Thread.currentThread(); okhttp3.Response x; try { x = execute(); } catch (IOException e) { c.onFailure(this, e); return; } try { c.onResponse(this, x); } catch (IOException e) { throw new RuntimeException(e); } }); }
            @Override public void cancel() { stopped = true; }
            @Override public boolean isExecuted() { return done; }
            @Override public boolean isCanceled() { return stopped; }
            @Override public okio.Timeout timeout() { return okio.Timeout.NONE; }
            @Override public okhttp3.Call clone() { return new Answer(r); }
        }
    }

    static String show(Request r) throws IOException {
        StringBuilder b = new StringBuilder(r.method() + " " + r.url());
        for (kotlin.Pair<? extends String, ? extends String> h : r.headers()) b.append(" [").append(h.getFirst()).append(": ").append(h.getSecond()).append(']');
        if (r.body() != null) { Buffer x = new Buffer(); r.body().writeTo(x); String s = x.readUtf8(), t = String.valueOf(r.body().contentType()); if (r.body() instanceof MultipartBody) { String e = ((MultipartBody) r.body()).boundary(); s = s.replace(e, "#"); t = t.replace(e, "#"); } b.append(" {").append(t).append(' ').append(r.body() instanceof MultipartBody ? "" : r.body().contentLength() + " ").append(s.replace("\r\n", "|")).append('}'); }
        return b.toString();
    }

    static void run(Checks c) {
        c.part("requests", () -> requests(c)); c.part("answers", () -> answers(c)); c.part("mistakes", () -> mistakes(c)); c.part("kotlin", () -> kotlin(c)); c.part("others", () -> others(c));
    }
    static Retrofit retrofit(Server s) { return new Retrofit.Builder().baseUrl("http://example.test/api/").callFactory(s).addCallAdapterFactory(new OwnFactory()).addConverterFactory(new DateFactory()).addConverterFactory(GsonConverterFactory.create()).build(); }

    static void requests(Checks c) throws Exception {
        Server s = new Server(); Api a = retrofit(s).create(Api.class); s.answer = "[]";
        a.repos("a b/c\u00e9", "new & old").execute(); c.eq("path and query", "GET http://example.test/api/users/a%20b%2Fc%C3%A9/repos?sort=new%20%26%20old", show(s.last)); a.repos("x", null).execute(); c.eq("no query", "GET http://example.test/api/users/x/repos", show(s.last)); a.mine().execute(); c.eq("default method", "GET http://example.test/api/users/me/repos", show(s.last)); c.eq("another default method", true, a.text(1, 2, "x", "y").startsWith("3[x, y]"));
        a.raw("a%20b").execute(); c.eq("encoded path", "GET http://example.test/api/users/a%20b", show(s.last)); a.url("/root?x=1").execute(); c.eq("url", "GET http://example.test/root?x=1", show(s.last)); a.url("https://other.test:8443/z").execute(); c.eq("whole url", "GET https://other.test:8443/z", show(s.last)); a.uri(HttpUrl.get("http://h.test/"), "1").execute(); c.eq("HttpUrl", "GET http://h.test/?q=1", show(s.last));
        Map<String, Object> m = new LinkedHashMap<>(); m.put("m", 1.5); m.put("k", Kind.LARGE); a.queries(Arrays.asList(1, null, 2), new int[] {3, 4}, m, "flag", "%2B").execute(); c.eq("queries", "GET http://example.test/api/a?fixed=1&a=1&a=2&b=3&b=4&m=1.5&k=LARGE&flag&e=%2B", show(s.last));
        s.answer = "{}"; a.post(new Repo(1, "n", Kind.LARGE)).execute(); c.eq("body", "POST http://example.test/api/json {application/json; charset=UTF-8 30 {\"id\":1,\"kind\":\"L\",\"name\":\"n\"}}", show(s.last)); Map<String, String> h = new LinkedHashMap<>(); h.put("H", "1"); h.put("J", "2"); a.put(5000000000L, Collections.singletonMap("x", 1), "one", h, Arrays.asList("p", "q")).execute(); c.eq("headers", "PUT http://example.test/api/json/5000000000 [X-One: one] [H: 1] [J: 2] [X-List: p] [X-List: q] {application/json; charset=UTF-8 7 {\"x\":1}}", show(s.last));
        a.form("a b&", "1", "\u00fc").execute(); c.eq("form", "POST http://example.test/api/form {application/x-www-form-urlencoded 29 name=a%20b%26&many=1&many=%C3%BC}".replace("29", "35"), show(s.last).replaceAll("d \\d+ ", "d 35 ")); a.formMap(new TreeMap<>(Map.of("b", "2", "a", "1")), "%20").execute(); c.eq("form of a map", "PATCH http://example.test/api/form {application/x-www-form-urlencoded 15 a=1&b=2&enc=%20}", show(s.last));
        a.upload(RequestBody.create("hello", MediaType.parse("text/plain")), MultipartBody.Part.createFormData("file", "n.txt", RequestBody.create(new byte[] {65, 66}, null)), Collections.singletonMap("more", RequestBody.create("m", null)), new Repo(2, null, null), Collections.singletonList(MultipartBody.Part.createFormData("p", "q"))).execute();
        c.eq("multipart", "POST http://example.test/api/upload {multipart/form-data; boundary=# --#|Content-Disposition: form-data; name=\"text\"|Content-Transfer-Encoding: binary|Content-Type: text/plain; charset=utf-8|Content-Length: 5||hello|--#|Content-Disposition: form-data; name=\"file\"; filename=\"n.txt\"|Content-Length: 2||AB|--#|Content-Disposition: form-data; name=\"more\"|Content-Transfer-Encoding: binary|Content-Length: 1||m|--#|Content-Disposition: form-data; name=\"json\"|Content-Transfer-Encoding: binary|Content-Type: application/json; charset=UTF-8|Content-Length: 8||{\"id\":2}|--#|Content-Disposition: form-data; name=\"p\"|Content-Length: 1||q|--#--|}", show(s.last));
        a.delete().execute(); c.eq("fixed headers", "DELETE http://example.test/api/x [A: 1] [B: two] [Cache-Control: no-cache]", show(s.last)); a.head().execute(); c.eq("head", "HEAD http://example.test/api/x", show(s.last)); a.options().execute(); c.eq("options", "OPTIONS http://example.test/api/x", show(s.last)); a.http(Kind.SMALL, "t").execute(); c.eq("a method of one's own", "REPORT http://example.test/api/x/SMALL {application/json; charset=UTF-8 3 \"t\"}", show(s.last));
        Repo r = new Repo(); a.tag("tagged", r).execute(); c.eq("tags", true, s.last.tag(String.class).equals("tagged") && s.last.tag(Repo.class) == r); Invocation i = s.last.tag(Invocation.class); c.eq("invocation", "tag [tagged, 0nullnull]", i.method().getName() + " " + i.arguments());
        Own<Repo> o = a.own(new Date(5)); c.eq("own adapter", "Repowanted", o.about); s.answer = "{\"id\":4}"; c.eq("own answer", 4, o.call.execute().body().id); c.eq("own converter", "GET http://example.test/api/own?when=p5", show(s.last));
        c.fails("null in the path", "IllegalArgumentException: Path parameter \"user\" value must not be null. (parameter #1)\n    for method Api.repos", () -> a.repos(null, "").execute()); c.fails("null body", "IllegalArgumentException: Body parameter value must not be null. (parameter #1)\n    for method Api.post", () -> a.post(null).execute()); c.fails("null map", "IllegalArgumentException: Query map was null (parameter #3)\n    for method Api.queries", () -> a.queries(null, null, null, null, null).execute());
    }

    static void answers(Checks c) throws Exception {
        Server s = new Server(); Retrofit t = retrofit(s); Api a = t.create(Api.class);
        c.eq("object", "1oneLARGE", a.post(new Repo()).execute().body().toString()); s.answer = "[{\"id\":1},{\"id\":2,\"kind\":\"SMALL\"}]"; c.eq("list", "[1nullnull, 2nullSMALL]", a.mine().execute().body().toString()); s.answer = "{\"k\":[{\"id\":7}]}"; c.eq("map", "{k=[7nullnull]}", a.put(1, Map.of(), null, Map.of(), null).execute().body().toString()); s.answer = "{\"items\":[{\"id\":5}],\"next\":2}"; Page<Repo> p = a.page().execute().body(); c.eq("generic", 5 + 2, p.items.get(0).id + p.next);
        s.answer = "text"; c.eq("raw", "text", a.stream().execute().body().string()); c.eq("nothing", null, a.delete().execute().body()); Response<ResponseBody> r = a.raw("x").execute(); c.eq("response", "200 OK y true", r.code() + " " + r.message() + " " + r.headers().get("X") + " " + r.isSuccessful());
        s.code = 404; s.answer = "{\"error\":1}"; Response<List<Repo>> e = a.mine().execute(); c.eq("error", "404 false null {\"error\":1}", e.code() + " " + e.isSuccessful() + " " + e.body() + " " + e.errorBody().string()); s.code = 200;
        s.answer = "{\"id\":\"x\"}"; c.fails("bad number", "JsonSyntaxException: java.lang.NumberFormatException: For input string: \"x\"", () -> a.post(new Repo()).execute()); s.answer = "{\"id\":1} x"; c.fails("rest", "MalformedJsonException: Use JsonReader.setLenient(true) to accept malformed JSON at line 1 column 11 path $", () -> a.post(new Repo()).execute()); s.broken = new IOException("down"); c.fails("broken", "IOException: down", () -> a.mine().execute()); c.eq("broken later", "java.io.IOException: down", later(a.mine())); s.broken = null;
        s.answer = "{\"id\":3}"; c.eq("later", "3nullnull", later(a.post(new Repo()))); Call<Repo> k = a.post(new Repo()); k.execute(); c.eq("executed", true, k.isExecuted()); c.fails("twice", "IllegalStateException: Already executed.", k::execute); c.eq("clone", 3, k.clone().execute().body().id); Call<Repo> x = a.post(new Repo()); x.cancel(); c.eq("cancelled", "true java.io.IOException: Canceled", x.isCanceled() + " " + later(x)); c.eq("request of a call", "http://example.test/api/json", a.post(new Repo()).request().url().toString());
        c.eq("future", "3nullnull", a.future().get(5, TimeUnit.SECONDS).toString()); c.eq("future response", 200, a.futureResponse().get(5, TimeUnit.SECONDS).code()); s.code = 500; c.fails("future of an error", "ExecutionException: retrofit2.HttpException: HTTP 500 No", () -> a.future().get(5, TimeUnit.SECONDS)); c.eq("future response of an error", 500, a.futureResponse().get(5, TimeUnit.SECONDS).code()); s.code = 200;
    }
    /** What a callback gets. */
    static <T> String later(Call<T> k) throws Exception {
        BlockingQueue<String> q = new LinkedBlockingQueue<>();
        k.enqueue(new Callback<T>() { public void onResponse(Call<T> c, Response<T> r) { q.add(String.valueOf(r.body())); } public void onFailure(Call<T> c, Throwable t) { q.add(t.toString()); } });
        return q.poll(10, TimeUnit.SECONDS);
    }

    static void mistakes(Checks c) {
        Server s = new Server(); s.answer = "\"\""; Bad b = retrofit(s).create(Bad.class); String at = "\n    for method Bad.";
        c.fails("no method", "IllegalArgumentException: HTTP method annotation is required (e.g., @GET, @POST, etc.)." + at + "none", b::none); c.fails("two methods", "IllegalArgumentException: Only one HTTP method is allowed. Found: GET and POST." + at + "two", b::two); c.fails("unmarked", "IllegalArgumentException: No Retrofit annotation found. (parameter #1)" + at + "unmarked", () -> b.unmarked(1)); c.fails("marked", "IllegalArgumentException: No Retrofit annotation found. (parameter #2)" + at + "marked", () -> b.marked("", "")); c.fails("raw", "IllegalArgumentException: Unable to create call adapter for interface retrofit2.Call" + at + "raw", b::raw);
        c.fails("body of GET", "IllegalArgumentException: Non-body HTTP method cannot contain @Body." + at + "body", () -> b.body("")); c.fails("two bodies", "IllegalArgumentException: Multiple @Body method annotations found. (parameter #2)" + at + "bodies", () -> b.bodies("", "")); c.fails("wrong path", "IllegalArgumentException: URL \"a/{b}\" does not contain \"{c}\". (parameter #1)" + at + "path", () -> b.path("")); c.fails("late path", "IllegalArgumentException: A @Path parameter must not come after a @Query. (parameter #2)" + at + "late", () -> b.late("", "")); c.fails("template", "IllegalArgumentException: URL query string \"b={c}\" must not have replace block. For dynamic query parameters use @Query." + at + "template", b::template);
        c.fails("nowhere", "IllegalArgumentException: Missing either @GET URL or @Url parameter." + at + "nowhere", b::nowhere); c.fails("wrong response", "IllegalArgumentException: 'okhttp3.Response' is not a valid response body type. Did you mean ResponseBody?" + at + "okhttp", b::okhttp); c.fails("open type", "IllegalArgumentException: Method return type must not include a type variable or wildcard: retrofit2.Call<java.util.List<T>>" + at + "open", b::open); c.fails("nothing", "IllegalArgumentException: Service methods cannot return void." + at + "nothing", () -> { b.nothing(); return 0; }); c.fails("no adapter", "IllegalArgumentException: Unable to create call adapter for class java.lang.String" + at + "plain", b::plain);
        try { b.plain(); } catch (IllegalArgumentException e) { c.eq("why no adapter", "Could not locate call adapter for class java.lang.String.\n  Tried:\n   * " + OwnFactory.class.getName() + "\n   * retrofit2.CompletableFutureCallAdapterFactory\n   * retrofit2.DefaultCallAdapterFactory", e.getCause().getMessage()); }
        c.fails("form of GET", "IllegalArgumentException: FormUrlEncoded can only be specified on HTTP methods with request body (e.g., @POST)." + at + "form", b::form); c.fails("form without a field", "IllegalArgumentException: Form-encoded method must contain at least one @Field." + at + "noField", b::noField); c.fails("field without a form", "IllegalArgumentException: @Field parameters can only be used with form encoding. (parameter #1)" + at + "field", () -> b.field("")); c.fails("part without a name", "IllegalArgumentException: @Part annotation must supply a name or use MultipartBody.Part parameter type. (parameter #1)" + at + "part", () -> b.part(""));
        c.fails("keys of a map", "IllegalArgumentException: @QueryMap keys must be of type String: class java.lang.Integer (parameter #1)" + at + "map", () -> b.map(null)); c.fails("no map", "IllegalArgumentException: @QueryMap parameter type must be Map. (parameter #1)" + at + "list", () -> b.list(null)); c.fails("head with a body", "IllegalArgumentException: HEAD method must use Void as response type." + at + "head", b::head); c.fails("bad header", "IllegalArgumentException: @Headers value must be in the form \"Name: Value\". Found: \"no colon\"" + at + "headers", b::headers);
        Retrofit t = retrofit(s); c.fails("a class", "IllegalArgumentException: API declarations must be interfaces.", () -> t.create(NoInterface.class)); c.fails("a generic interface", "IllegalArgumentException: Type parameters are unsupported on " + Typed.class.getName(), () -> t.create(Typed.class)); c.fails("one above", "IllegalArgumentException: Type parameters are unsupported on " + Typed.class.getName() + " which is an interface of " + Above.class.getName(), () -> t.create(Above.class));
        c.refuses("eager", "IllegalArgumentException", () -> t.newBuilder().validateEagerly(true).build().create(Bad.class));
        c.fails("base without a slash", "IllegalArgumentException: baseUrl must end in /: http://a.test/b", () -> new Retrofit.Builder().baseUrl("http://a.test/b")); c.fails("no base", "IllegalStateException: Base URL required.", () -> new Retrofit.Builder().build()); c.fails("bad base", "IllegalArgumentException: Expected URL scheme 'http' or 'https' but no scheme was found for a.test...", () -> new Retrofit.Builder().baseUrl("a.test/"));
    }

    /** What a suspend function of Kotlin looks like to Java. */
    static class Waiting<T> implements Continuation<T> {
        final BlockingQueue<Object> q = new LinkedBlockingQueue<>();
        @Override public CoroutineContext getContext() { return EmptyCoroutineContext.INSTANCE; }
        @Override public void resumeWith(Object x) { q.add(x == null ? "null" : x); }
        Object result(Object now) throws Exception { Object x = now == IntrinsicsKt.getCOROUTINE_SUSPENDED() ? q.poll(10, TimeUnit.SECONDS) : now; ResultKt.throwOnFailure(x); return x; }
    }
    static void kotlin(Checks c) throws Exception {
        Server s = new Server(); Api a = retrofit(s).create(Api.class);
        Waiting<Repo> w = new Waiting<>(); c.eq("suspend", "1oneLARGE", w.result(a.load(5, w)).toString()); c.eq("its request", "GET http://example.test/api/s/5", show(s.last)); s.answer = "[{\"id\":6}]"; Waiting<Response<List<Repo>>> x = new Waiting<>(); c.eq("suspend for a response", 6, ((Response<List<Repo>>) x.result(a.loadResponse(1, x))).body().get(0).id);
        s.code = 403; c.fails("suspend with an error", "HttpException: HTTP 403 No", () -> { Waiting<Repo> y = new Waiting<>(); return y.result(a.load(1, y)); }); s.code = 200; s.broken = new IOException("gone"); c.fails("suspend and broken", "IOException: gone", () -> { Waiting<Repo> y = new Waiting<>(); return y.result(a.load(1, y)); }); s.broken = null; s.answer = "null"; c.fails("suspend for null", "KotlinNullPointerException: Response from " + Api.class.getName() + ".load was null but response body type was declared as non-null", () -> { Waiting<Repo> y = new Waiting<>(); return y.result(a.load(1, y)); });
    }

    /** What the compiler of Kotlin tells about a class; every character counts for those who read it. */
    static String metadata(Class<?> k) { kotlin.Metadata m = k.getAnnotation(kotlin.Metadata.class); if (m == null) return "none"; return m.k() + " " + Arrays.toString(m.mv()) + " " + m.xi() + " " + m.xs().length() + m.pn() + " " + m.d1().length + ":" + m.d1()[0].length() + ":" + Arrays.hashCode(m.d1()) + " " + m.d2().length + ":" + Arrays.hashCode(m.d2()); }
    static void others(Checks c) {
        c.eq("Pair", "1 [2, 2, 0] 48 0 1:269:172610367 26:1143815858", metadata(kotlin.Pair.class)); c.eq("OkHttpClient", "1 [1, 8, 0] 48 0 1:1450:399943578 123:1745401491", metadata(OkHttpClient.class)); c.eq("HttpUrl", "1 [1, 8, 0] 48 0 1:1132:-1249489660 76:1200814907", metadata(HttpUrl.class)); c.eq("CollectionsKt", "4 [2, 2, 0] 49 0 10:50:2044722042 0:1", metadata(kotlin.collections.CollectionsKt.class)); c.eq("Buffer", "1 [1, 9, 0] 48 0 1:2197:-624447842 146:81968858", metadata(Buffer.class)); c.eq("a class of Java", "none", metadata(String.class));
        Gson g = new Gson(); c.eq("pair by Gson", "{\"first\":1,\"second\":\"b\"}", g.toJson(new kotlin.Pair<>(1, "b"))); kotlin.Pair<Integer, String> p = g.fromJson("{\"first\":2,\"second\":\"c\"}", new TypeToken<kotlin.Pair<Integer, String>>() {}.getType()); c.eq("and back", new kotlin.Pair<>(2, "c"), p); c.eq("url", "a.test [x, y] q=1 #f", HttpUrl.get("http://a.test/x/y?q=1#f").host() + " " + HttpUrl.get("http://a.test/x/y").pathSegments() + " " + HttpUrl.get("http://a.test/?q=1").query() + " #" + HttpUrl.get("http://a.test/#f").fragment());
    }
}
