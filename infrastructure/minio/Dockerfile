FROM golang:1.25-alpine AS build
ENV CGO_ENABLED=0 GOMAXPROCS=2 GOMEMLIMIT=1400MiB
RUN --mount=type=cache,target=/go/pkg/mod --mount=type=cache,target=/root/.cache/go-build \
    go install -trimpath -ldflags="-s -w" github.com/minio/minio@RELEASE.2025-10-15T17-29-55Z

FROM alpine:3.22
COPY --from=build /go/bin/minio /usr/local/bin/minio
RUN mkdir /data && chown 10001:10001 /data
USER 10001
ENV HOME=/tmp
ENTRYPOINT ["minio"]
CMD ["server", "/data", "--console-address", ":9001"]
