package reactor.core.publisher;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Mono mínimo y perezoso SOLO para verificar la lógica sin Reactor real. */
public class Mono<T> {
    final Supplier<Optional<T>> thunk;

    Mono(Supplier<Optional<T>> thunk) { this.thunk = thunk; }

    public static <T> Mono<T> just(T v) { java.util.Objects.requireNonNull(v); return new Mono<>(() -> Optional.of(v)); }
    public static <T> Mono<T> justOrEmpty(T v) { return new Mono<>(() -> Optional.ofNullable(v)); }
    public static <T> Mono<T> justOrEmpty(Optional<? extends T> v) { return new Mono<>(() -> v.map(x -> (T) x)); }
    public static <T> Mono<T> empty() { return new Mono<>(Optional::empty); }
    public static <T> Mono<T> error(Throwable t) { return new Mono<>(() -> { throw sneaky(t); }); }
    public static <T> Mono<T> error(Supplier<? extends Throwable> s) { return new Mono<>(() -> { throw sneaky(s.get()); }); }
    public static <T> Mono<T> defer(Supplier<? extends Mono<? extends T>> s) { return new Mono<>(() -> ((Mono<T>) s.get()).thunk.get()); }
    public static Mono<Void> fromRunnable(Runnable r) { return new Mono<>(() -> { r.run(); return Optional.empty(); }); }
    public static <T> Mono<T> fromSupplier(Supplier<? extends T> s) { return new Mono<>(() -> Optional.ofNullable(s.get())); }

    static RuntimeException sneaky(Throwable t) {
        if (t instanceof RuntimeException r) return r;
        if (t instanceof Error e) throw e;
        return new RuntimeException(t);
    }

    public <R> Mono<R> map(Function<? super T, ? extends R> f) { return new Mono<>(() -> thunk.get().map(v -> (R) f.apply(v))); }
    public <R> Mono<R> flatMap(Function<? super T, ? extends Mono<? extends R>> f) {
        return new Mono<>(() -> { Optional<T> v = thunk.get(); return v.isPresent() ? ((Mono<R>) f.apply(v.get())).thunk.get() : Optional.empty(); });
    }
    public <R> Flux<R> flatMapMany(Function<? super T, ? extends Flux<? extends R>> f) {
        return new Flux<>(() -> { Optional<T> v = thunk.get(); return v.isPresent() ? (List<R>) f.apply(v.get()).thunk.get() : List.of(); });
    }
    public Mono<T> filter(java.util.function.Predicate<? super T> p) { return new Mono<>(() -> thunk.get().filter(p)); }
    public Mono<T> switchIfEmpty(Mono<? extends T> alt) { return new Mono<>(() -> { Optional<T> v = thunk.get(); return v.isPresent() ? v : ((Mono<T>) alt).thunk.get(); }); }
    public Mono<T> defaultIfEmpty(T d) { return new Mono<>(() -> { Optional<T> v = thunk.get(); return v.isPresent() ? v : Optional.of(d); }); }
    public Mono<Boolean> hasElement() { return new Mono<>(() -> Optional.of(thunk.get().isPresent())); }
    public Mono<Void> then() { return new Mono<>(() -> { thunk.get(); return Optional.empty(); }); }
    public <V> Mono<V> then(Mono<V> next) { return new Mono<>(() -> { thunk.get(); return next.thunk.get(); }); }
    public <V> Mono<V> thenReturn(V v) { return new Mono<>(() -> { thunk.get(); return Optional.of(v); }); }
    public Mono<T> doOnSuccess(Consumer<? super T> c) { return new Mono<>(() -> { Optional<T> v = thunk.get(); c.accept(v.orElse(null)); return v; }); }
    public Mono<T> doOnNext(Consumer<? super T> c) { return new Mono<>(() -> { Optional<T> v = thunk.get(); v.ifPresent(c); return v; }); }
    public Mono<T> doOnError(Consumer<? super Throwable> c) { return new Mono<>(() -> { try { return thunk.get(); } catch (RuntimeException e) { c.accept(e); throw e; } }); }
    public <E extends Throwable> Mono<T> onErrorMap(Class<E> type, Function<? super E, ? extends Throwable> f) {
        return new Mono<>(() -> { try { return thunk.get(); } catch (RuntimeException e) { if (type.isInstance(e)) throw sneaky(f.apply(type.cast(e))); throw e; } });
    }
    public Mono<T> onErrorResume(Function<? super Throwable, ? extends Mono<? extends T>> f) {
        return new Mono<>(() -> { try { return thunk.get(); } catch (RuntimeException e) { return ((Mono<T>) f.apply(e)).thunk.get(); } });
    }
    public <E extends Throwable> Mono<T> onErrorResume(Class<E> type, Function<? super E, ? extends Mono<? extends T>> f) {
        return new Mono<>(() -> { try { return thunk.get(); } catch (RuntimeException e) { if (type.isInstance(e)) return ((Mono<T>) f.apply(type.cast(e))).thunk.get(); throw e; } });
    }
    public <R> Mono<R> cast(Class<R> c) { return map(c::cast); }
    public T block() { return thunk.get().orElse(null); }
    public void subscribe() { thunk.get(); }
    public void subscribe(Consumer<? super T> ok, Consumer<? super Throwable> err) { try { thunk.get().ifPresent(ok); } catch (RuntimeException e) { err.accept(e); } }
}
