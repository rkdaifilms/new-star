FROM golang:1.23-alpine AS build
WORKDIR /src
COPY go.mod ./
RUN go mod download
COPY . .
RUN CGO_ENABLED=0 GOOS=linux go build -trimpath -ldflags="-s -w" -o /out/newstar-live-api ./cmd/api

FROM gcr.io/distroless/static-debian12:nonroot
WORKDIR /
COPY --from=build /out/newstar-live-api /newstar-live-api
EXPOSE 8091
USER nonroot:nonroot
ENTRYPOINT ["/newstar-live-api"]
