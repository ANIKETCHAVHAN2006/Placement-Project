# Backup tool: mysqldump (same version as the database) + age encryption. Run by deploy/scripts/backup.sh.
FROM alpine:3.20 AS age
ARG TARGETARCH=amd64
ARG AGE_VERSION=1.2.1
RUN apk add --no-cache curl \
 && case "$TARGETARCH" in \
      amd64) SUM=7df45a6cc87d4da11cc03a539a7470c15b1041ab2b396af088fe9990f7c79d50 ;; \
      arm64) SUM=57fd79a7ece5fe501f351b9dd51a82fbee1ea8db65a8839db17f5c080245e99f ;; \
      *) echo "unsupported architecture $TARGETARCH" && exit 1 ;; \
    esac \
 && curl -fsSL -o /tmp/age.tgz "https://github.com/FiloSottile/age/releases/download/v${AGE_VERSION}/age-v${AGE_VERSION}-linux-${TARGETARCH}.tar.gz" \
 && echo "$SUM  /tmp/age.tgz" | sha256sum -c - \
 && tar -xzf /tmp/age.tgz -C /tmp

FROM mysql:8.4
COPY --from=age /tmp/age/age /tmp/age/age-keygen /usr/local/bin/
COPY backup.sh restore.sh /usr/local/bin/
RUN sed -i "s/\r$//" /usr/local/bin/backup.sh /usr/local/bin/restore.sh \
 && chmod +x /usr/local/bin/backup.sh /usr/local/bin/restore.sh
ENTRYPOINT ["/usr/local/bin/backup.sh"]
