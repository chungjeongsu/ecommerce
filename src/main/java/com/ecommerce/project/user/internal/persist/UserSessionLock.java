package com.ecommerce.project.user.internal.persist;

import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import java.util.stream.IntStream;

public final class UserSessionLock {

    private final ReentrantLock[] locks = IntStream.range(0, 256)
            .mapToObj(index -> new ReentrantLock())
            .toArray(ReentrantLock[]::new);

    public <T> T withLock(final long userId, final Supplier<T> work) {
        ReentrantLock lock = locks[Math.floorMod(Long.hashCode(userId), locks.length)];
        lock.lock();
        try {
            return work.get();
        } finally {
            lock.unlock();
        }
    }
}
