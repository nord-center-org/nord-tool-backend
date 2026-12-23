# Imagens base fixadas por digest (atualize com o Dependabot ou conferindo o digest no Docker Hub).
FROM maven:3.9.16-eclipse-temurin-21@sha256:99e61abcff91a9b1333463bd8451fb18495d6eba9250ac66a338b518f8278320 AS build
WORKDIR /build
COPY pom.xml .
# Retentativas do Maven quando o Maven Central recusa por excesso de acessos (429) ou fica indisponível (503).
COPY .mvn ./.mvn
RUN mvn -B -q dependency:go-offline

COPY src ./src
# Os testes rodam no CI (pipeline-dev.yml); a imagem só empacota.
RUN mvn -B -q clean package -DskipTests

FROM eclipse-temurin:21-jre-jammy@sha256:c49679030e6d840bd2ec87f6f0fe4bef44f788db4b80128c2b09f71563aa1a7f
RUN groupadd --system --gid 10001 nord && useradd --system --uid 10001 --gid nord --no-create-home nord
WORKDIR /app
COPY --from=build --chown=nord:nord /build/target/*.jar app.jar
USER 10001

# Heap fixa de 512 MB (o Railway cobra pela memória usada; heap maior só adia o GC). Encerra em OutOfMemory
# em vez de seguir degradado. Para mudar sem rebuild, sobrescreva JAVA_TOOL_OPTIONS nas variáveis do serviço.
ENV JAVA_TOOL_OPTIONS="-Xms256m -Xmx512m -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError -Djava.io.tmpdir=/tmp"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
