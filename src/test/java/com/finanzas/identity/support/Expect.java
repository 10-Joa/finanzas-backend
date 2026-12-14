package com.finanzas.identity.support;

/** Ayuda para comprobar que algo lanza una excepción y poder inspeccionarla (por ejemplo su code). */
public final class Expect {

    private Expect() {
    }

    @FunctionalInterface
    public interface Action {
        void run() throws Throwable;
    }

    public static <T extends Throwable> T thrown(Class<T> type, Action action) {
        try {
            action.run();
        } catch (Throwable error) {
            if (type.isInstance(error)) {
                return type.cast(error);
            }
            throw new AssertionError("Se esperaba " + type.getSimpleName() + " pero se lanzó " + error, error);
        }
        throw new AssertionError("Se esperaba " + type.getSimpleName() + " pero no se lanzó nada");
    }
}
