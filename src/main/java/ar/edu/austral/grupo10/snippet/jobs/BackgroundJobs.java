package ar.edu.austral.grupo10.snippet.jobs;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

// Pone a andar, junto con el servicio, el envío de trabajos y la escucha de los servicios de
// lenguaje. Cada uno va en su hilo. Si falla Redis o la base, espera y vuelve a probar: los pedidos
// HTTP siguen andando.
@Component
@ConditionalOnProperty(name = "background-jobs.enabled", matchIfMissing = true)
class BackgroundJobs implements SmartLifecycle {

    private static final Logger LOG = LoggerFactory.getLogger(BackgroundJobs.class);
    private static final Duration DISPATCH_EVERY = Duration.ofSeconds(1);
    private static final Duration PAUSE_AFTER_ERROR = Duration.ofSeconds(2);
    private static final Duration STOP_TIMEOUT = MessageStream.MAX_WAIT.plusSeconds(10);

    private final JobDispatcher dispatcher;
    private final LanguageVersions versions;
    private final List<MessageConsumer<?>> consumers = new ArrayList<>();

    private volatile boolean running;
    private ExecutorService executor;

    BackgroundJobs(
            JobDispatcher dispatcher,
            LanguageVersions versions,
            List<BackgroundOperation<?>> operations,
            StringRedisTemplate redis,
            JsonMapper json) {
        this.dispatcher = dispatcher;
        this.versions = versions;
        for (BackgroundOperation<?> operation : operations) {
            consumers.add(resultsOf(operation, redis, json));
        }
        consumers.add(
                new MessageConsumer<>(
                        new MessageStream(redis, "language-versions"),
                        VersionAnnouncement.class,
                        versions::register,
                        json));
    }

    private static <R extends JobResult> MessageConsumer<R> resultsOf(
            BackgroundOperation<R> operation, StringRedisTemplate redis, JsonMapper json) {
        return new MessageConsumer<>(
                new MessageStream(redis, operation.name() + "-results"),
                operation.resultType(),
                new ResultHandler<>(operation),
                json);
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();
        threads.execute(this::dispatch);
        consumers.forEach(consumer -> threads.execute(() -> consume(consumer)));
        executor = threads;
    }

    // Deja terminar lo que está en curso. Lo que no llegue queda pendiente y sigue al arrancar.
    @Override
    public synchronized void stop() {
        ExecutorService threads = executor;
        if (threads == null) {
            return;
        }
        running = false;
        executor = null;
        threads.shutdown();
        try {
            if (!threads.awaitTermination(STOP_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
                threads.shutdownNow();
            }
        } catch (InterruptedException e) {
            threads.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    private void dispatch() {
        while (running) {
            boolean done = attempt(versions::revalidate) && attempt(dispatcher::dispatch);
            pause(done ? DISPATCH_EVERY : PAUSE_AFTER_ERROR);
        }
    }

    // Después de un error se prepara de nuevo el stream: si Redis volvió vacío, hay que crearlo.
    private void consume(MessageConsumer<?> consumer) {
        while (running) {
            boolean ready = attempt(consumer::prepare);
            while (running && ready) {
                ready = attempt(consumer::processNext);
            }
            if (running) {
                pause(PAUSE_AFTER_ERROR);
            }
        }
    }

    private boolean attempt(Runnable action) {
        try {
            action.run();
            return true;
        } catch (RuntimeException e) {
            if (running) {
                LOG.warn("Fallaron los trabajos en segundo plano, se reintenta: {}", e.toString());
            }
            return false;
        }
    }

    private static void pause(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
