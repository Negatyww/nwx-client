package dev.nwx.core.manager.client;

import com.google.common.collect.Lists;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.Entity;
import dev.nwx.core.Managers;
import dev.nwx.core.manager.IManager;
import dev.nwx.events.impl.EventPostTick;
import dev.nwx.events.impl.EventSync;
import dev.nwx.events.impl.EventTick;
import dev.nwx.features.modules.Module;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class AsyncManager implements IManager {
    private ClientService clientService = new ClientService();
    public static ExecutorService executor = Executors.newCachedThreadPool();
    private volatile Iterable<Entity> threadSafeEntityList = Collections.emptyList();
    private volatile List<AbstractClientPlayerEntity> threadSafePlayersList = Collections.emptyList();
    public final AtomicBoolean ticking = new AtomicBoolean(false);
    private static final AtomicBoolean stopped = new AtomicBoolean(false);

    public static void sleep(int delay) {
        try {
            Thread.sleep(delay);
        } catch (Exception ignored) {
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPostTick(EventPostTick e) {
        if (mc.world == null) return;

        threadSafeEntityList = Lists.newArrayList(mc.world.getEntities());
        threadSafePlayersList = Lists.newArrayList(mc.world.getPlayers());
        ticking.set(false);
    }

    public Iterable<Entity> getAsyncEntities() {
        return threadSafeEntityList;
    }

    public List<AbstractClientPlayerEntity> getAsyncPlayers() {
        return threadSafePlayersList;
    }

    public AsyncManager() {
        clientService.setName("AsyncProcessor");
        clientService.setDaemon(true);
        clientService.start();
    }

    @EventHandler
    public void onSync(EventSync e) {
        if (stopped.get()) return;
        if (!clientService.isAlive()) {
            clientService = new ClientService();
            clientService.setName("AsyncProcessor");
            clientService.setDaemon(true);
            clientService.start();
        }
    }

    /**
     * Self-destruct: zatrzymuje watek asynchroniczny i executor. Zero I/O.
     */
    public void shutdown() {
        if (!stopped.compareAndSet(false, true)) return;
        try {
            clientService.interrupt();
        } catch (Throwable ignored) {
        }
        try {
            executor.shutdownNow();
        } catch (Throwable ignored) {
        }
    }

    public static class ClientService extends Thread {
        @Override
        public void run() {
            while (!Thread.currentThread().isInterrupted() && !stopped.get()) {
                try {
                    if (!stopped.get() && !Module.fullNullCheck()) {
                        for (Module module : Managers.MODULE.modules) {
                            if (stopped.get() || Thread.currentThread().isInterrupted()) {
                                return;
                            }
                            if (module.isEnabled()) {
                                try {
                                    module.onThread();
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                        Thread.sleep(100);
                    } else {
                        Thread.yield();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable ignored) {
                    if (stopped.get() || Thread.currentThread().isInterrupted()) {
                        return;
                    }
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onTick(EventTick e) {
        ticking.set(true);
    }

    public void run(Runnable runnable, long delay) {
        executor.execute(() -> {
            if (stopped.get() || Thread.currentThread().isInterrupted()) {
                return;
            }
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Throwable ignored) {
                return;
            }
            if (stopped.get() || Thread.currentThread().isInterrupted()) {
                return;
            }
            try {
                runnable.run();
            } catch (Throwable ignored) {
            }
        });
    }

    public void run(Runnable r) {
        if (stopped.get()) {
            return;
        }
        try {
            executor.execute(() -> {
                if (stopped.get() || Thread.currentThread().isInterrupted()) {
                    return;
                }
                try {
                    r.run();
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }
    }
}
