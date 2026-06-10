# Kafka 部署说明

用于网关访问日志事件流。

## 1. 端口

| 端口 | 用途 |
|---|---|
| 9092 | Docker 网络内部访问 |
| 9094 | 宿主机/外部应用访问 |
| 8083 | Kafka UI |

如果 Java 服务运行在 Docker 外，连接地址使用：

```text
KAFKA_BOOTSTRAP_SERVERS=虚拟机IP:9094
```

如果 Java 服务和 Kafka 在同一个 compose 网络内，连接地址使用：

```text
KAFKA_BOOTSTRAP_SERVERS=kafka:9092
```

## 2. 启动

在虚拟机上执行：

```bash
cd docs/dev-ops/kafka
export KAFKA_ADVERTISED_HOST=虚拟机IP
docker compose -f docker-compose-kafka.yml up -d
```

本机开发且 Java 服务也跑在本机时：

```bash
cd docs/dev-ops/kafka
export KAFKA_ADVERTISED_HOST=127.0.0.1
docker compose -f docker-compose-kafka.yml up -d
```

## 3. 检查

```bash
docker ps | grep kafka
docker exec -it kafka kafka-topics.sh --bootstrap-server localhost:9092 --list
docker exec -it kafka kafka-topics.sh --bootstrap-server localhost:9092 --describe --topic group-buy-gateway-access-log
```

Kafka UI：

```text
http://虚拟机IP:8083
```

## 4. Topic

启动后会自动创建：

```text
group-buy-gateway-access-log
group-buy-gateway-access-log-dlq
```

## 5. 测试生产和消费

生产测试消息：

```bash
docker exec -it kafka kafka-console-producer.sh \
  --bootstrap-server localhost:9092 \
  --topic group-buy-gateway-access-log
```

输入一行 JSON：

```json
{"traceId":"test-trace","path":"/api/v1/user/login","statusCode":200}
```

消费测试消息：

```bash
docker exec -it kafka kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 \
  --topic group-buy-gateway-access-log \
  --from-beginning
```

## 6. 常见问题

如果外部 Java 服务连不上 Kafka，优先检查：

- `KAFKA_ADVERTISED_HOST` 是否设置为虚拟机 IP。
- 虚拟机防火墙是否开放 `9094`。
- Java 服务使用的是否是 `虚拟机IP:9094`，不是 `kafka:9092`。
- Docker 容器是否健康。

查看日志：

```bash
docker logs -f kafka
docker logs -f kafka-init
docker logs -f kafka-ui
```
