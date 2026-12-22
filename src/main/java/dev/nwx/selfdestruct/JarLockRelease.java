package dev.nwx.selfdestruct;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Path;

/**
 * Zwalnia uchwyty trzymane przez Fabric na wlasnym jarze, zeby dalo sie go
 * usunac juz w trakcie dzialania gry (Windows blokuje usuniecie otwartego
 * pliku - sharing violation).
 *
 * Fabric trzyma jar moda w dwoch miejscach:
 *   1. ModContainerImpl.getRootPaths() - otwarty ZipFileSystem (zipfs),
 *   2. KnotClassLoader$DynamicURLClassLoader - URLClassLoader z JarLoaderami.
 *
 * Zamykamy zipfs i podmieniamy urlLoader na swiezy (te same URL-e), a stary
 * zamykamy. Dzieki temu inne jary (Minecraft, Fabric API) nadal laduja sie
 * leniwie, a nwx-1.0.0.jar nie jest juz trzymany przez proces.
 */
final class JarLockRelease {

    private JarLockRelease() {
    }

    static void release(Path jar, boolean restoreLoader) {
        closeJarFileSystem(jar);
        releaseLoader(restoreLoader);
    }

    private static void closeJarFileSystem(Path jar) {
        try {
            URI fileUri = jar.toAbsolutePath().normalize().toUri();
            // Ten sam format URI, ktorego uzywa Fabric FileSystemUtil.
            URI jarUri = new URI("jar:" + fileUri.getScheme(), fileUri.getHost(),
                    fileUri.getPath(), fileUri.getFragment());
            FileSystem fs = FileSystems.getFileSystem(jarUri);
            if (fs != FileSystems.getDefault() && fs.isOpen()) {
                fs.close();
            }
        } catch (Throwable ignored) {
            // brak otwartego zipfs dla tego pliku - nic nie szkodzi
        }
    }

    private static void releaseLoader(boolean restoreLoader) {
        ClassLoader loader = JarLockRelease.class.getClassLoader();
        if (loader == null) {
            return;
        }

        String name = loader.getClass().getName();
        if ("net.fabricmc.loader.impl.launch.knot.KnotClassLoader".equals(name)) {
            releaseKnotLoader(loader, restoreLoader);
        } else if ("net.fabricmc.loader.impl.launch.knot.KnotCompatibilityClassLoader".equals(name)
                && !restoreLoader && loader instanceof URLClassLoader urlLoader) {
            // W trybie pracy nie zamykamy tego loadera - nie da sie go podmienic
            // bez otwierania modulow java.base. Przy wyjsciu z JVM jest juz bezpiecznie.
            try {
                urlLoader.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void releaseKnotLoader(ClassLoader loader, boolean restoreLoader) {
        try {
            Field field = loader.getClass().getDeclaredField("urlLoader");
            field.setAccessible(true);
            Object old = field.get(loader);
            if (!(old instanceof URLClassLoader oldUrlLoader)) {
                return;
            }

            if (restoreLoader) {
                URL[] urls = oldUrlLoader.getURLs();
                URLClassLoader fresh = createDynamicLoader(old.getClass(), urls);
                if (fresh == null) {
                    return;
                }
                // Najpierw podmieniamy pole, zeby gra nie trafila na zamkniety loader.
                field.set(loader, fresh);
            }
            oldUrlLoader.close();
        } catch (Throwable ignored) {
            // jesli refleksja sie nie uda, Cleaner odlozy usuniecie do wyjscia JVM
        }
    }

    private static URLClassLoader createDynamicLoader(Class<?> dynamicClass, URL[] urls) {
        try {
            Constructor<?> constructor = dynamicClass.getDeclaredConstructor(URL[].class);
            constructor.setAccessible(true);
            return (URLClassLoader) constructor.newInstance((Object) urls);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
