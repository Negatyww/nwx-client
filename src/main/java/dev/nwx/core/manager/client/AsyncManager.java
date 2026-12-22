package dev.nwx.core.manager.client;

import com.google.common.collect.Lists;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.Entity;
import dev.nwx.core.Managers;
import dev.nwx.features.cmd.Command;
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
                        Managers.MODULE.modules.forEach(m -> {
                            if (m.isEnabled()) m.onThread();
                        });
                        Thread.sleep(100);
                    } else Thread.yield();
                } catch (Exception exception) {
                    exception.printStackTrace();
                    Command.sendMessage(exception.getMessage());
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
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
            runnable.run();
        });
    }

    public void run(Runnable r) {
        executor.execute(r);
    }
}
