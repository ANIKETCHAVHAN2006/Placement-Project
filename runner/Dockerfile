# PlaceHub code runner: compilers + the small runner service. Runs student code; see runner.py for the isolation.
FROM eclipse-temurin:21-jdk-alpine
RUN apk add --no-cache python3 gcc g++ musl-dev tini \
 && for u in 10001 10002 10003 10004; do adduser -D -H -u $u -s /sbin/nologin run$u; done \
 && mkdir -p /sandbox && chmod 711 /sandbox
COPY runner.py /opt/runner/runner.py
RUN sed -i 's/\r$//' /opt/runner/runner.py
ENV RUNNER_PORT=8090 RUNNER_WORKDIR=/sandbox
EXPOSE 8090
HEALTHCHECK --interval=30s --timeout=5s CMD wget -qO- http://127.0.0.1:8090/health >/dev/null || exit 1
# tini as process 1 collects the orphaned processes student code leaves behind (they would pile up as zombies).
ENTRYPOINT ["/sbin/tini", "--"]
CMD ["python3", "-u", "/opt/runner/runner.py"]
