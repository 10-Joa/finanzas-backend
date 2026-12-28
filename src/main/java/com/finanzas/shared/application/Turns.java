package com.finanzas.shared.application;

import com.finanzas.shared.domain.TooManyRequestsException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import reactor.core.publisher.Mono;

/**
 * Cuántos trabajos pesados se hacen a la vez, entre todos y por persona. Quien no tiene turno no espera: recibe un 429. En
 * memoria, como {@link RequestLimiter}: vale para una sola instancia.
 */
public final class Turns {

    private final Semaphore free;
    private final int perPerson;
    private final String busy;
    private final ConcurrentHashMap<String, Integer> taken = new ConcurrentHashMap<>();

    public Turns(int atOnce, int perPerson, String busy) {
        this.free = new Semaphore(atOnce);
        this.perPerson = perPerson;
        this.busy = busy;
    }

    /** El turno se devuelve pase lo que pase: al terminar, al fallar o si la persona se desconecta. */
    public <T> Mono<T> with(String person, Mono<T> work) {
        return Mono.defer(() -> {
            if (!take(person)) {
                throw new TooManyRequestsException("AUTH_TOO_MANY_ATTEMPTS", busy, 10);
            }
            return work.doFinally(signal -> giveBack(person));
        });
    }

    private boolean take(String person) {
        if (taken.merge(person, 1, Integer::sum) <= perPerson && free.tryAcquire()) {
            return true;
        }
        release(person);
        return false;
    }

    private void giveBack(String person) {
        free.release();
        release(person);
    }

    private void release(String person) {
        taken.computeIfPresent(person, (who, count) -> count == 1 ? null : count - 1);
    }
}
