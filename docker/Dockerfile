# syntax=docker/dockerfile:1

FROM maven:3.9.9-eclipse-temurin-17 AS construction
WORKDIR /src
COPY . .
# Les connecteurs vont dans /opt/spark/jars : on écarte ce que Spark embarque déjà.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp package dependency:copy-dependencies \
      -DincludeScope=runtime \
      -DexcludeGroupIds=org.scala-lang \
      -DexcludeArtifactIds=hadoop-client-api,hadoop-client-runtime,spark-tags_2.12,lz4-java,snappy-java,zstd-jni,slf4j-api,commons-logging,jsr305

FROM eclipse-temurin:17-jre AS producteur
RUN useradd --system producteur
COPY --from=construction /src/producteur/target/producteur.jar /app/producteur.jar
USER producteur
ENTRYPOINT ["java", "-Xmx256m", "-jar", "/app/producteur.jar"]

FROM apache/spark:3.5.3-scala2.12-java17-ubuntu AS spark
USER root
RUN mkdir -p /checkpoints /opt/spark/app && chown spark:spark /checkpoints
COPY --from=construction /src/traitement/target/dependency/ /opt/spark/jars/
COPY --from=construction /src/traitement/target/traitement.jar /opt/spark/app/traitement.jar
USER spark

# Airflow lance spark-submit en mode client : il lui faut Java et la même distribution Spark.
FROM apache/airflow:2.10.3-python3.11 AS airflow
USER root
RUN apt-get update \
    && apt-get install -y --no-install-recommends openjdk-17-jre-headless procps \
    && rm -rf /var/lib/apt/lists/*
COPY --from=spark /opt/spark /opt/spark
ENV SPARK_HOME=/opt/spark
ENV PATH="${PATH}:/opt/spark/bin"
USER airflow
