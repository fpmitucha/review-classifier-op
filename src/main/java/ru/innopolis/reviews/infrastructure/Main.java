package ru.innopolis.reviews.infrastructure;

import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Clock;
import java.util.logging.Logger;
import ru.innopolis.reviews.adapters.FileAuditStore;
import ru.innopolis.reviews.adapters.FileModelLoader;
import ru.innopolis.reviews.adapters.HttpApi;
import ru.innopolis.reviews.adapters.HttpQualityNotifier;
import ru.innopolis.reviews.adapters.InMemoryMetrics;
import ru.innopolis.reviews.application.ClassificationService;
import ru.innopolis.reviews.application.RequestValidator;

public final class Main {
    private static final Logger LOG = Logger.getLogger(Main.class.getName());
    private Main() {}
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Pass the configuration file path");
        Config config = Config.load(Path.of(args[0]), System.getenv());
        var model = FileModelLoader.load(config.modelPath(), config.threshold(), config.modelVersion());
        var audit = new FileAuditStore(config.auditPath());
        var client = HttpClient.newBuilder().connectTimeout(config.qualityTimeout())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var notifier = new HttpQualityNotifier(client, config.qualityUrl(), config.qualityTimeout());
        var service = new ClassificationService(new RequestValidator(config.maxTextLength()), model,
                audit, notifier, Clock.systemUTC());
        var api = new HttpApi(config.host(), config.port(), config.threads(), config.maxRequestBytes(),
                service, new InMemoryMetrics());
        Runtime.getRuntime().addShutdownHook(new Thread(() -> { api.close(); client.close(); }));
        api.start();
        LOG.info("Review service started on " + config.host() + ":" + api.port()
                + "; model=" + config.modelVersion());
    }
}
