package java.util.concurrent;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

public interface CompletionStage<T> {
    <U> CompletionStage<U> thenApply(Function<? super T, ? extends U> f);
    <U> CompletionStage<U> thenApplyAsync(Function<? super T, ? extends U> f);
    <U> CompletionStage<U> thenApplyAsync(Function<? super T, ? extends U> f, Executor e);
    CompletionStage<Void> thenAccept(Consumer<? super T> f);
    CompletionStage<Void> thenAcceptAsync(Consumer<? super T> f);
    CompletionStage<Void> thenAcceptAsync(Consumer<? super T> f, Executor e);
    CompletionStage<Void> thenRun(Runnable f);
    CompletionStage<Void> thenRunAsync(Runnable f);
    CompletionStage<Void> thenRunAsync(Runnable f, Executor e);
    <U, V> CompletionStage<V> thenCombine(CompletionStage<? extends U> o, BiFunction<? super T, ? super U, ? extends V> f);
    <U, V> CompletionStage<V> thenCombineAsync(CompletionStage<? extends U> o, BiFunction<? super T, ? super U, ? extends V> f);
    <U, V> CompletionStage<V> thenCombineAsync(CompletionStage<? extends U> o, BiFunction<? super T, ? super U, ? extends V> f, Executor e);
    <U> CompletionStage<Void> thenAcceptBoth(CompletionStage<? extends U> o, BiConsumer<? super T, ? super U> f);
    <U> CompletionStage<Void> thenAcceptBothAsync(CompletionStage<? extends U> o, BiConsumer<? super T, ? super U> f);
    <U> CompletionStage<Void> thenAcceptBothAsync(CompletionStage<? extends U> o, BiConsumer<? super T, ? super U> f, Executor e);
    CompletionStage<Void> runAfterBoth(CompletionStage<?> o, Runnable f);
    CompletionStage<Void> runAfterBothAsync(CompletionStage<?> o, Runnable f);
    CompletionStage<Void> runAfterBothAsync(CompletionStage<?> o, Runnable f, Executor e);
    <U> CompletionStage<U> applyToEither(CompletionStage<? extends T> o, Function<? super T, U> f);
    <U> CompletionStage<U> applyToEitherAsync(CompletionStage<? extends T> o, Function<? super T, U> f);
    <U> CompletionStage<U> applyToEitherAsync(CompletionStage<? extends T> o, Function<? super T, U> f, Executor e);
    CompletionStage<Void> acceptEither(CompletionStage<? extends T> o, Consumer<? super T> f);
    CompletionStage<Void> acceptEitherAsync(CompletionStage<? extends T> o, Consumer<? super T> f);
    CompletionStage<Void> acceptEitherAsync(CompletionStage<? extends T> o, Consumer<? super T> f, Executor e);
    CompletionStage<Void> runAfterEither(CompletionStage<?> o, Runnable f);
    CompletionStage<Void> runAfterEitherAsync(CompletionStage<?> o, Runnable f);
    CompletionStage<Void> runAfterEitherAsync(CompletionStage<?> o, Runnable f, Executor e);
    <U> CompletionStage<U> thenCompose(Function<? super T, ? extends CompletionStage<U>> f);
    <U> CompletionStage<U> thenComposeAsync(Function<? super T, ? extends CompletionStage<U>> f);
    <U> CompletionStage<U> thenComposeAsync(Function<? super T, ? extends CompletionStage<U>> f, Executor e);
    <U> CompletionStage<U> handle(BiFunction<? super T, Throwable, ? extends U> f);
    <U> CompletionStage<U> handleAsync(BiFunction<? super T, Throwable, ? extends U> f);
    <U> CompletionStage<U> handleAsync(BiFunction<? super T, Throwable, ? extends U> f, Executor e);
    CompletionStage<T> whenComplete(BiConsumer<? super T, ? super Throwable> f);
    CompletionStage<T> whenCompleteAsync(BiConsumer<? super T, ? super Throwable> f);
    CompletionStage<T> whenCompleteAsync(BiConsumer<? super T, ? super Throwable> f, Executor e);
    CompletionStage<T> exceptionally(Function<Throwable, ? extends T> f);
    default CompletionStage<T> exceptionallyAsync(Function<Throwable, ? extends T> f) { return handle((v, t) -> t == null ? this : this.<T>handleAsync((w, x) -> f.apply(x))).thenCompose(s -> s); }
    default CompletionStage<T> exceptionallyAsync(Function<Throwable, ? extends T> f, Executor e) { return handle((v, t) -> t == null ? this : this.<T>handleAsync((w, x) -> f.apply(x), e)).thenCompose(s -> s); }
    default CompletionStage<T> exceptionallyCompose(Function<Throwable, ? extends CompletionStage<T>> f) { return handle((v, t) -> t == null ? this : f.apply(t)).thenCompose(s -> s); }
    default CompletionStage<T> exceptionallyComposeAsync(Function<Throwable, ? extends CompletionStage<T>> f) { return handle((v, t) -> t == null ? this : this.handleAsync((w, x) -> f.apply(x)).thenCompose(s -> s)).thenCompose(s -> s); }
    default CompletionStage<T> exceptionallyComposeAsync(Function<Throwable, ? extends CompletionStage<T>> f, Executor e) { return handle((v, t) -> t == null ? this : this.handleAsync((w, x) -> f.apply(x), e).thenCompose(s -> s)).thenCompose(s -> s); }
    CompletableFuture<T> toCompletableFuture();
}
