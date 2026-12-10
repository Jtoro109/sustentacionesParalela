package co.edu.unal.paralela;

import java.util.concurrent.Phaser;

/**
 * Clase que envuelve para implementar promedio iterativo usando
 * phasers de java.
 */
public final class OneDimAveragingPhaser {
    /**
     * Constructor por defecto.
     */
    private OneDimAveragingPhaser() {
    }

    /**
     * Implementación secuencial de un promedio iteractivo unidimensional.
     *
     * @param iterations El número de iteraciones que deben ser ejecutadas
     * @param myNew Un arreglo 'double' que inicia como el arreglo de salida
     * @param myVal Un arreglo 'double' que contiene la entrada inicial
     *        del problema del promedio iterativo 
     * @param n El tamaño de este problema
     */
    public static void runSequential(final int iterations, final double[] myNew,
            final double[] myVal, final int n) {
        double[] next = myNew;
        double[] curr = myVal;

        for (int iter = 0; iter < iterations; iter++) {
            for (int j = 1; j <= n; j++) {
                next[j] = (curr[j - 1] + curr[j + 1]) / 2.0;
            }
            double[] tmp = curr;
            curr = next;
            next = tmp;
        }
    }

    /**
     * Un ejemplo de implmentación paralela de promedio iterativo unidimiensional
     * que utiliza phasers como una barrera simple (arriveAndAwaitAdvance).
     *
     * @param iterations El número de iteraciones que deben ser ejecutadas
     * @param myNew Un arreglo 'double' que inicia como el arreglo de salida
     * @param myVal Un arreglo 'double' que contiene la entrada inicial
     *        del problema del promedio iterativo 
     * @param tasks El número de hilos/tareas para procesar 
     */
    public static void runParallelBarrier(final int iterations,
            final double[] myNew, final double[] myVal, final int n,
            final int tasks) {
        Phaser ph = new Phaser(0);
        ph.bulkRegister(tasks);

        Thread[] threads = new Thread[tasks];

        for (int ii = 0; ii < tasks; ii++) {
            final int i = ii;

            threads[ii] = new Thread(() -> {
                double[] threadPrivateMyVal = myVal;
                double[] threadPrivateMyNew = myNew;

                for (int iter = 0; iter < iterations; iter++) {
                    final int left = i * (n / tasks) + 1;
                    final int right = (i + 1) * (n / tasks);

                    for (int j = left; j <= right; j++) {
                        threadPrivateMyNew[j] = (threadPrivateMyVal[j - 1]
                            + threadPrivateMyVal[j + 1]) / 2.0;
                    }
                    ph.arriveAndAwaitAdvance();

                    double[] temp = threadPrivateMyNew;
                    threadPrivateMyNew = threadPrivateMyVal;
                    threadPrivateMyVal = temp;
                }
            });
            threads[ii].start();
        }

        for (int ii = 0; ii < tasks; ii++) {
            try {
                threads[ii].join();
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }
    }

    /**
     * Un ejemplo de implementación paralela de promedio iterativo unidimensional
     * que utiliza los APIs phaser.arrive y phaser.awaitAdvance para traslapar 
     * la computación interna con la terminación de la barrera (Fuzzy Barrier / Split-Phase Barrier).
     *
     * EXPLICACIÓN PARA LA SUSTENTACIÓN:
     * 1. Concepto de Barrera Difusa (Fuzzy Barrier / Split-Phase):
     *    - En una barrera rígida tradicional (runParallelBarrier), todos los hilos se bloquean con
     *      arriveAndAwaitAdvance(), impidiendo que un hilo continúe calculando mientras los demás terminan.
     *    - Una Fuzzy Barrier divide la sincronización en dos fases:
     *      * arrive(): Señala que el hilo terminó de computar sus datos de frontera (los bordes 'left' y 'right').
     *      * awaitAdvance(phase): Espera a que los vecinos hayan emitido su arrive() antes de avanzar de iteración.
     * 2. Traslape de Computación y Comunicación (Overlap):
     *    - Un hilo solo comparte con sus vecinos izquierdo (i-1) y derecho (i+1) los valores frontera.
     *    - Paso 1: Computar las fronteras locales (left y right).
     *    - Paso 2: Ejecutar phs[i].arrive(), avisando a los vecinos que las fronteras están listas.
     *    - Paso 3: Computar los puntos interiores (left + 1 a right - 1). Durante este cómputo,
     *      ¡los hilos vecinos avanzan concurrentemente sin esperar a nadie!
     *    - Paso 4: Esperar phs[i-1].awaitAdvance(iter) y phs[i+1].awaitAdvance(iter) para iniciar la siguiente iteración.
     * 3. Manejo de fases dinámicas en Java Phaser:
     *    - Cada phs[i] inicia en la fase 0. Al llamar arrive(), la fase de ese phaser avanza a iter + 1.
     *    - awaitAdvance(iter) bloquea únicamente si el phaser aún está en la fase 'iter'; en cuanto
     *      el vecino llama arrive(), la fase cambia y desbloquea inmediatamente la ejecución.
     *
     * @param iterations El número de iteraciones que deben ser ejecutadas
     * @param myNew Un arreglo 'double' que inicia como el arreglo de salida
     * @param myVal Un arreglo 'double' que contiene la entrada inicial
     *        del problema del promedio iterativo 
     * @param tasks El número de hilos/tareas para procesar 
     */
    public static void runParallelFuzzyBarrier(final int iterations,
            final double[] myNew, final double[] myVal, final int n,
            final int tasks) {

        Phaser[] phs = new Phaser[tasks];
        for (int i = 0; i < phs.length; i++) {
            phs[i] = new Phaser(1);
        }

        Thread[] threads = new Thread[tasks];

        for (int ii = 0; ii < tasks; ii++) {
            final int i = ii;

            threads[ii] = new Thread(() -> {
                double[] threadPrivateMyVal = myVal;
                double[] threadPrivateMyNew = myNew;

                final int left = i * (n / tasks) + 1;
                final int right = (i + 1) * (n / tasks);

                for (int iter = 0; iter < iterations; iter++) {
                    // 1. Computar los elementos frontera que necesitan los vecinos
                    threadPrivateMyNew[left] = (threadPrivateMyVal[left - 1]
                            + threadPrivateMyVal[left + 1]) / 2.0;

                    if (right > left) {
                        threadPrivateMyNew[right] = (threadPrivateMyVal[right - 1]
                                + threadPrivateMyVal[right + 1]) / 2.0;
                    }

                    // 2. Notificar a los vecinos que las fronteras de esta iteración están listas
                    phs[i].arrive();

                    // 3. Traslape de trabajo útil: Computar los elementos interiores independientes
                    for (int j = left + 1; j <= right - 1; j++) {
                        threadPrivateMyNew[j] = (threadPrivateMyVal[j - 1]
                                + threadPrivateMyVal[j + 1]) / 2.0;
                    }

                    // 4. Esperar que los vecinos adyacentes hayan completado su llegada en la fase actual
                    if (i - 1 >= 0) {
                        phs[i - 1].awaitAdvance(iter);
                    }
                    if (i + 1 < tasks) {
                        phs[i + 1].awaitAdvance(iter);
                    }

                    // 5. Intercambiar referencias de arreglos para la siguiente iteración
                    double[] temp = threadPrivateMyNew;
                    threadPrivateMyNew = threadPrivateMyVal;
                    threadPrivateMyVal = temp;
                }
            });
            threads[ii].start();
        }

        for (int ii = 0; ii < tasks; ii++) {
            try {
                threads[ii].join();
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }
    }
}
