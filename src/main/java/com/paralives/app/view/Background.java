package com.paralives.app.view;

import javax.swing.SwingWorker;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Runs slow work (database, network) off the Swing thread and hands the result back to it. */
public final class Background {
    private Background() {
    }

    public static <T> void run(Supplier<T> work, Consumer<T> onDone) {
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() {
                return work.get();
            }

            @Override
            protected void done() {
                try {
                    onDone.accept(get());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException exception) {
                    throw new IllegalStateException(exception.getCause());
                }
            }
        }.execute();
    }
}
