FROM eclipse-temurin:25-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl libjxl-dev libheif-dev libwebp-dev && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY application.jar .
ENV KOMGA_CONFIGDIR=/config
ENTRYPOINT ["java","--enable-native-access=ALL-UNNAMED","-jar","/app/application.jar"]
