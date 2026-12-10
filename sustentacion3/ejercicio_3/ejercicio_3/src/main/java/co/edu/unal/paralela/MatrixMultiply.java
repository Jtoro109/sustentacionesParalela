package co.edu.unal.paralela;

import static edu.rice.pcdp.PCDP.forseq2d;
import static edu.rice.pcdp.PCDP.forallChunked;

public final class MatrixMultiply {
    private MatrixMultiply() {
    }

    public static void seqMatrixMultiply(final double[][] A, final double[][] B,
            final double[][] C, final int N) {
        forseq2d(0, N - 1, 0, N - 1, (i, j) -> {
            C[i][j] = 0.0;
            for (int k = 0; k < N; k++) {
                C[i][j] += A[i][k] * B[k][j];
            }
        });
    }

    public static void parMatrixMultiply(final double[][] A, final double[][] B,
            final double[][] C, final int N) {
        forallChunked(0, N - 1, (i) -> {
            final double[] aRow = A[i];
            final double[] cRow = C[i];

            for (int j = 0; j < N; j++) {
                cRow[j] = 0.0;
            }

            for (int k = 0; k < N; k++) {
                final double aik = aRow[k];
                final double[] bRow = B[k];
                for (int j = 0; j < N; j++) {
                    cRow[j] += aik * bRow[j];
                }
            }
        });
    }
}
