resource "aws_iam_role" "ecs_task_execution_role" {
  name = "${local.name_prefix}-ecs-exec-role"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Principal = {
        Service = "ecs-tasks.amazonaws.com"
      }
      Action = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_role_policy_attachment" "ecs_task_execution_role_policy" {
  role       = aws_iam_role.ecs_task_execution_role.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

resource "aws_ecs_cluster" "main" {
  name = "${local.name_prefix}-cluster"
}

locals {
  product_db_image_uri   = "${aws_ecr_repository.database_node.repository_url}:latest"
  cart_db_image_uri      = "${aws_ecr_repository.database_node.repository_url}:latest"
  product_image_uri      = "${aws_ecr_repository.product_service.repository_url}:latest"
  shoppingcart_image_uri = "${aws_ecr_repository.shoppingcart_service.repository_url}:latest"
  warehouse_image_uri    = "${aws_ecr_repository.warehouse_service.repository_url}:latest"
  cca_image_uri          = "${aws_ecr_repository.cca_service.repository_url}:latest"
}

# ---------- Task Definitions ----------

resource "aws_ecs_task_definition" "product_db_leader" {
  family                   = "${local.name_prefix}-product-db-leader"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = 512
  memory                   = 1024
  execution_role_arn       = aws_iam_role.ecs_task_execution_role.arn

  container_definitions = jsonencode([{
    name      = "product-db-leader"
    image     = local.product_db_image_uri
    essential = true
    portMappings = [{
      containerPort = 8080
      hostPort      = 8080
      protocol      = "tcp"
    }]
    environment = [
      { name = "MODE", value = "leader-follower" },
      { name = "ROLE", value = "leader" },
      { name = "NODE_ID", value = "product-leader" },
      { name = "WRITE_QUORUM_SIZE", value = "3" },
      { name = "READ_QUORUM_SIZE", value = "1" },
      { name = "FOLLOWER_URLS", value = "http://product-db-f1.${local.internal_domain}:8080,http://product-db-f2.${local.internal_domain}:8080" }
    ]
  }])
}

resource "aws_ecs_task_definition" "product_db_f1" {
  family                   = "${local.name_prefix}-product-db-f1"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = 512
  memory                   = 1024
  execution_role_arn       = aws_iam_role.ecs_task_execution_role.arn

  container_definitions = jsonencode([{
    name      = "product-db-f1"
    image     = local.product_db_image_uri
    essential = true
    portMappings = [{
      containerPort = 8080
      hostPort      = 8080
      protocol      = "tcp"
    }]
    environment = [
      { name = "MODE", value = "leader-follower" },
      { name = "ROLE", value = "follower" },
      { name = "NODE_ID", value = "product-f1" }
    ]
  }])
}

resource "aws_ecs_task_definition" "product_db_f2" {
  family                   = "${local.name_prefix}-product-db-f2"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = 512
  memory                   = 1024
  execution_role_arn       = aws_iam_role.ecs_task_execution_role.arn

  container_definitions = jsonencode([{
    name      = "product-db-f2"
    image     = local.product_db_image_uri
    essential = true
    portMappings = [{
      containerPort = 8080
      hostPort      = 8080
      protocol      = "tcp"
    }]
    environment = [
      { name = "MODE", value = "leader-follower" },
      { name = "ROLE", value = "follower" },
      { name = "NODE_ID", value = "product-f2" }
    ]
  }])
}

resource "aws_ecs_task_definition" "cart_db_leader" {
  family                   = "${local.name_prefix}-cart-db-leader"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = 512
  memory                   = 1024
  execution_role_arn       = aws_iam_role.ecs_task_execution_role.arn

  container_definitions = jsonencode([{
    name      = "cart-db-leader"
    image     = local.cart_db_image_uri
    essential = true
    portMappings = [{
      containerPort = 8080
      hostPort      = 8080
      protocol      = "tcp"
    }]
    environment = [
      { name = "MODE", value = "leader-follower" },
      { name = "ROLE", value = "leader" },
      { name = "NODE_ID", value = "cart-leader" },
      { name = "WRITE_QUORUM_SIZE", value = "1" },
      { name = "READ_QUORUM_SIZE", value = "1" },
      { name = "FOLLOWER_URLS", value = "http://cart-db-f1.${local.internal_domain}:8080,http://cart-db-f2.${local.internal_domain}:8080" }
    ]
  }])
}

resource "aws_ecs_task_definition" "cart_db_f1" {
  family                   = "${local.name_prefix}-cart-db-f1"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = 512
  memory                   = 1024
  execution_role_arn       = aws_iam_role.ecs_task_execution_role.arn

  container_definitions = jsonencode([{
    name      = "cart-db-f1"
    image     = local.cart_db_image_uri
    essential = true
    portMappings = [{
      containerPort = 8080
      hostPort      = 8080
      protocol      = "tcp"
    }]
    environment = [
      { name = "MODE", value = "leader-follower" },
      { name = "ROLE", value = "follower" },
      { name = "NODE_ID", value = "cart-f1" }
    ]
  }])
}

resource "aws_ecs_task_definition" "cart_db_f2" {
  family                   = "${local.name_prefix}-cart-db-f2"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = 512
  memory                   = 1024
  execution_role_arn       = aws_iam_role.ecs_task_execution_role.arn

  container_definitions = jsonencode([{
    name      = "cart-db-f2"
    image     = local.cart_db_image_uri
    essential = true
    portMappings = [{
      containerPort = 8080
      hostPort      = 8080
      protocol      = "tcp"
    }]
    environment = [
      { name = "MODE", value = "leader-follower" },
      { name = "ROLE", value = "follower" },
      { name = "NODE_ID", value = "cart-f2" }
    ]
  }])
}

resource "aws_ecs_task_definition" "rabbitmq" {
  family                   = "${local.name_prefix}-rabbitmq"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = 512
  memory                   = 1024
  execution_role_arn       = aws_iam_role.ecs_task_execution_role.arn

  container_definitions = jsonencode([{
    name      = "rabbitmq"
    image     = "rabbitmq:3-management"
    essential = true
    portMappings = [
      {
        containerPort = 5672
        hostPort      = 5672
        protocol      = "tcp"
      },
      {
        containerPort = 15672
        hostPort      = 15672
        protocol      = "tcp"
      }
    ]
    environment = [
      { name = "RABBITMQ_DEFAULT_USER", value = "admin" },
      { name = "RABBITMQ_DEFAULT_PASS", value = "admin123" }
    ]
  }])
}

resource "aws_ecs_task_definition" "product_service" {
  family                   = "${local.name_prefix}-product-service"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = 512
  memory                   = 1024
  execution_role_arn       = aws_iam_role.ecs_task_execution_role.arn

  container_definitions = jsonencode([{
    name      = "product-service"
    image     = local.product_image_uri
    essential = true
    portMappings = [{
      containerPort = 8080
      hostPort      = 8080
      protocol      = "tcp"
    }]
    environment = [
      { name = "KVDB_BASE_URL", value = "http://product-db-leader.${local.internal_domain}:8080" },
      { name = "DELAY_USE_LOG_NORMAL", value = "true" }
    ]
  }])
}

resource "aws_ecs_task_definition" "warehouse" {
  family                   = "${local.name_prefix}-warehouse"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = 512
  memory                   = 1024
  execution_role_arn       = aws_iam_role.ecs_task_execution_role.arn

  container_definitions = jsonencode([{
    name      = "warehouse"
    image     = local.warehouse_image_uri
    essential = true
    portMappings = [{
      containerPort = 8080
      hostPort      = 8080
      protocol      = "tcp"
    }]
    environment = [
      { name = "SPRING_RABBITMQ_HOST", value = "rabbitmq.${local.internal_domain}" },
      { name = "SPRING_RABBITMQ_PORT", value = "5672" },
      { name = "SPRING_RABBITMQ_USERNAME", value = "admin" },
      { name = "SPRING_RABBITMQ_PASSWORD", value = "admin123" },
      { name = "SHIP_QUEUE", value = "ship-order" },
      { name = "CONSUMER_CONCURRENCY", value = "4" },
      { name = "DELAY_USE_LOG_NORMAL", value = "true" }
    ]
  }])
}

resource "aws_ecs_task_definition" "cca" {
  family                   = "${local.name_prefix}-cca"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = 512
  memory                   = 1024
  execution_role_arn       = aws_iam_role.ecs_task_execution_role.arn

  container_definitions = jsonencode([{
    name      = "cca"
    image     = local.cca_image_uri
    essential = true
    portMappings = [{
      containerPort = 8080
      hostPort      = 8080
      protocol      = "tcp"
    }]
    environment = [
      { name = "DELAY_USE_LOG_NORMAL", value = "true" }
    ]
  }])
}

resource "aws_ecs_task_definition" "shoppingcart" {
  family                   = "${local.name_prefix}-shoppingcart"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = 1024
  memory                   = 2048
  execution_role_arn       = aws_iam_role.ecs_task_execution_role.arn

  container_definitions = jsonencode([{
    name      = "shoppingcart"
    image     = local.shoppingcart_image_uri
    essential = true
    portMappings = [{
      containerPort = 8080
      hostPort      = 8080
      protocol      = "tcp"
    }]
    environment = [
      { name = "KVDB_BASE_URL", value = "http://cart-db-leader.${local.internal_domain}:8080" },
      { name = "PRODUCT_SERVICE_BASE_URL", value = "http://product-service.${local.internal_domain}:8080" },
      { name = "WAREHOUSE_SERVICE_BASE_URL", value = "http://warehouse.${local.internal_domain}:8080" },
      { name = "CCA_SERVICE_BASE_URL", value = "http://cca.${local.internal_domain}:8080" },
      { name = "SPRING_RABBITMQ_HOST", value = "rabbitmq.${local.internal_domain}" },
      { name = "SPRING_RABBITMQ_PORT", value = "5672" },
      { name = "SPRING_RABBITMQ_USERNAME", value = "admin" },
      { name = "SPRING_RABBITMQ_PASSWORD", value = "admin123" },
      { name = "SHIP_QUEUE", value = "ship-order" },
      { name = "DELAY_USE_LOG_NORMAL", value = "true" }
    ]
  }])
}

# ---------- ECS Services ----------

resource "aws_ecs_service" "product_db_leader" {
  name            = "product-db-leader"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.product_db_leader.arn
  desired_count   = 1
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = [aws_subnet.public_1.id, aws_subnet.public_2.id]
    security_groups  = [aws_security_group.ecs.id]
    assign_public_ip = true
  }

  service_registries {
    registry_arn = aws_service_discovery_service.product_db_leader.arn
  }
}

resource "aws_ecs_service" "product_db_f1" {
  name            = "product-db-f1"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.product_db_f1.arn
  desired_count   = 1
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = [aws_subnet.public_1.id, aws_subnet.public_2.id]
    security_groups  = [aws_security_group.ecs.id]
    assign_public_ip = true
  }

  service_registries {
    registry_arn = aws_service_discovery_service.product_db_f1.arn
  }
}

resource "aws_ecs_service" "product_db_f2" {
  name            = "product-db-f2"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.product_db_f2.arn
  desired_count   = 1
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = [aws_subnet.public_1.id, aws_subnet.public_2.id]
    security_groups  = [aws_security_group.ecs.id]
    assign_public_ip = true
  }

  service_registries {
    registry_arn = aws_service_discovery_service.product_db_f2.arn
  }
}

resource "aws_ecs_service" "cart_db_leader" {
  name            = "cart-db-leader"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.cart_db_leader.arn
  desired_count   = 1
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = [aws_subnet.public_1.id, aws_subnet.public_2.id]
    security_groups  = [aws_security_group.ecs.id]
    assign_public_ip = true
  }

  service_registries {
    registry_arn = aws_service_discovery_service.cart_db_leader.arn
  }
}

resource "aws_ecs_service" "cart_db_f1" {
  name            = "cart-db-f1"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.cart_db_f1.arn
  desired_count   = 1
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = [aws_subnet.public_1.id, aws_subnet.public_2.id]
    security_groups  = [aws_security_group.ecs.id]
    assign_public_ip = true
  }

  service_registries {
    registry_arn = aws_service_discovery_service.cart_db_f1.arn
  }
}

resource "aws_ecs_service" "cart_db_f2" {
  name            = "cart-db-f2"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.cart_db_f2.arn
  desired_count   = 1
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = [aws_subnet.public_1.id, aws_subnet.public_2.id]
    security_groups  = [aws_security_group.ecs.id]
    assign_public_ip = true
  }

  service_registries {
    registry_arn = aws_service_discovery_service.cart_db_f2.arn
  }
}

resource "aws_ecs_service" "rabbitmq" {
  name            = "rabbitmq"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.rabbitmq.arn
  desired_count   = 1
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = [aws_subnet.public_1.id, aws_subnet.public_2.id]
    security_groups  = [aws_security_group.ecs.id]
    assign_public_ip = true
  }

  service_registries {
    registry_arn = aws_service_discovery_service.rabbitmq.arn
  }
}

resource "aws_ecs_service" "product_service" {
  name            = "product-service"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.product_service.arn
  desired_count   = 1
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = [aws_subnet.public_1.id, aws_subnet.public_2.id]
    security_groups  = [aws_security_group.ecs.id]
    assign_public_ip = true
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.product_service.arn
    container_name   = "product-service"
    container_port   = 8080
  }

  service_registries {
    registry_arn = aws_service_discovery_service.product_service.arn
  }

  depends_on = [aws_lb_listener.http]
}

resource "aws_ecs_service" "warehouse" {
  name            = "warehouse"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.warehouse.arn
  desired_count   = 1
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = [aws_subnet.public_1.id, aws_subnet.public_2.id]
    security_groups  = [aws_security_group.ecs.id]
    assign_public_ip = true
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.warehouse.arn
    container_name   = "warehouse"
    container_port   = 8080
  }

  service_registries {
    registry_arn = aws_service_discovery_service.warehouse.arn
  }

  depends_on = [aws_lb_listener.http]
}

resource "aws_ecs_service" "cca" {
  name            = "cca"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.cca.arn
  desired_count   = 1
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = [aws_subnet.public_1.id, aws_subnet.public_2.id]
    security_groups  = [aws_security_group.ecs.id]
    assign_public_ip = true
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.cca.arn
    container_name   = "cca"
    container_port   = 8080
  }

  service_registries {
    registry_arn = aws_service_discovery_service.cca.arn
  }

  depends_on = [aws_lb_listener.http]
}

resource "aws_ecs_service" "shoppingcart" {
  name            = "shoppingcart"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.shoppingcart.arn
  desired_count   = 1
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = [aws_subnet.public_1.id, aws_subnet.public_2.id]
    security_groups  = [aws_security_group.ecs.id]
    assign_public_ip = true
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.shoppingcart.arn
    container_name   = "shoppingcart"
    container_port   = 8080
  }

  service_registries {
    registry_arn = aws_service_discovery_service.shoppingcart.arn
  }

  depends_on = [aws_lb_listener.http]
}