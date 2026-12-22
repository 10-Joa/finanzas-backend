package reactor.core.publisher;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Flux mínimo y perezoso SOLO para verificar la lógica sin Reactor real. */
public class Flux<T> {
    final Supplier<List<T>> thunk;

    Flux(Supplier<List<T>> thunk) { this.thunk = thunk; }

    public static <T> Flux<T> fromIterable(Iterable<? extends T> it) { return new Flux<>(() -> { List<T> l = new ArrayList<>(); it.forEach(l::add); return l; }); }
    public static <T> Flux<T> empty() { return new Flux<>(List::of); }
    public <R> Flux<R> map(Function<? super T, ? extends R> f) { return new Flux<>(() -> { List<R> out = new ArrayList<>(); for (T t : thunk.get()) out.add(f.apply(t)); return out; }); }
    public Flux<T> filter(Predicate<? super T> p) { return new Flux<>(() -> thunk.get().stream().filter(p).toList()); }
    public <R> Flux<R> concatMap(Function<? super T, ? extends Mono<? extends R>> f) {
        return new Flux<>(() -> { List<R> out = new ArrayList<>(); for (T t : thunk.get()) { Optional<R> r = ((Mono<R>) f.apply(t)).thunk.get(); r.ifPresent(out::add); } return out; });
    }
    public Mono<Boolean> hasElements() { return new Mono<>(() -> Optional.of(!thunk.get().isEmpty())); }
    public Mono<List<T>> collectList() { return new Mono<>(() -> Optional.of(thunk.get())); }
}
