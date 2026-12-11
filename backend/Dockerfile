FROM rust:1.83-bookworm AS builder
WORKDIR /src
COPY Cargo.toml ./
COPY src ./src
RUN cargo build --release

FROM gcr.io/distroless/cc-debian12:nonroot
WORKDIR /app
COPY --from=builder /src/target/release/volna-server /usr/local/bin/volna-server
ENV VOLNA_ADDR=0.0.0.0:20833
ENV VOLNA_DB_PATH=/data/volna.vdb
ENV VOLNA_DB_MAX_MB=512
VOLUME ["/data"]
EXPOSE 20833
ENTRYPOINT ["/usr/local/bin/volna-server"]
