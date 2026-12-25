package com.maintenance.producteur;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicLong;

/** Publie les mesures en JSON. La clé est l'identifiant machine, ce qui garantit l'ordre par machine. */
public final class Publieur implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(Publieur.class);

    private final ObjectMapper json = new ObjectMapper();
    private final Producer<String, String> producteur;
    private final String topic;
    private final AtomicLong envoyes = new AtomicLong();
    private final AtomicLong echecs = new AtomicLong();

    public Publieur(String serveurs, String topic) {
        this(new KafkaProducer<>(proprietes(serveurs)), topic);
    }

    Publieur(Producer<String, String> producteur, String topic) {
        this.producteur = producteur;
        this.topic = topic;
    }

    private static Properties proprietes(String serveurs) {
        Properties p = new Properties();
        p.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, serveurs);
        p.put(ProducerConfig.CLIENT_ID_CONFIG, "producteur-capteurs");
        p.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        p.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        p.put(ProducerConfig.ACKS_CONFIG, "all");
        p.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
        p.put(ProducerConfig.COMPRESSION_TYPE_CONFIG, "lz4");
        p.put(ProducerConfig.LINGER_MS_CONFIG, 20);
        return p;
    }

    public void publier(Mesure mesure) throws JsonProcessingException {
        ProducerRecord<String, String> message =
                new ProducerRecord<>(topic, mesure.machineId(), json.writeValueAsString(mesure));
        producteur.send(message, (meta, erreur) -> {
            if (erreur == null) {
                envoyes.incrementAndGet();
            } else {
                echecs.incrementAndGet();
                LOG.error("Échec d'envoi pour {}", mesure.machineId(), erreur);
            }
        });
    }

    public long envoyes() {
        return envoyes.get();
    }

    public long echecs() {
        return echecs.get();
    }

    @Override
    public void close() {
        producteur.close(Duration.ofSeconds(10));
    }
}
