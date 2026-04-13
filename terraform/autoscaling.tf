resource "aws_appautoscaling_target" "product_service" {
  max_capacity       = 3
  min_capacity       = 1
  resource_id        = "service/${aws_ecs_cluster.main.name}/${aws_ecs_service.product_service.name}"
  scalable_dimension = "ecs:service:DesiredCount"
  service_namespace  = "ecs"
}

resource "aws_appautoscaling_target" "cca" {
  max_capacity       = 3
  min_capacity       = 1
  resource_id        = "service/${aws_ecs_cluster.main.name}/${aws_ecs_service.cca.name}"
  scalable_dimension = "ecs:service:DesiredCount"
  service_namespace  = "ecs"
}

resource "aws_appautoscaling_target" "shoppingcart" {
  max_capacity       = 3
  min_capacity       = 1
  resource_id        = "service/${aws_ecs_cluster.main.name}/${aws_ecs_service.shoppingcart.name}"
  scalable_dimension = "ecs:service:DesiredCount"
  service_namespace  = "ecs"
}

resource "aws_appautoscaling_target" "warehouse" {
  max_capacity       = 3
  min_capacity       = 1
  resource_id        = "service/${aws_ecs_cluster.main.name}/${aws_ecs_service.warehouse.name}"
  scalable_dimension = "ecs:service:DesiredCount"
  service_namespace  = "ecs"
}

resource "aws_appautoscaling_policy" "product_cpu" {
  name               = "${local.name_prefix}-product-cpu"
  policy_type        = "TargetTrackingScaling"
  resource_id        = aws_appautoscaling_target.product_service.resource_id
  scalable_dimension = aws_appautoscaling_target.product_service.scalable_dimension
  service_namespace  = aws_appautoscaling_target.product_service.service_namespace

  target_tracking_scaling_policy_configuration {
    predefined_metric_specification {
      predefined_metric_type = "ECSServiceAverageCPUUtilization"
    }
    target_value = 60
  }
}

resource "aws_appautoscaling_policy" "cca_cpu" {
  name               = "${local.name_prefix}-cca-cpu"
  policy_type        = "TargetTrackingScaling"
  resource_id        = aws_appautoscaling_target.cca.resource_id
  scalable_dimension = aws_appautoscaling_target.cca.scalable_dimension
  service_namespace  = aws_appautoscaling_target.cca.service_namespace

  target_tracking_scaling_policy_configuration {
    predefined_metric_specification {
      predefined_metric_type = "ECSServiceAverageCPUUtilization"
    }
    target_value = 60
  }
}

resource "aws_appautoscaling_policy" "shoppingcart_memory" {
  name               = "${local.name_prefix}-shoppingcart-memory"
  policy_type        = "TargetTrackingScaling"
  resource_id        = aws_appautoscaling_target.shoppingcart.resource_id
  scalable_dimension = aws_appautoscaling_target.shoppingcart.scalable_dimension
  service_namespace  = aws_appautoscaling_target.shoppingcart.service_namespace

  target_tracking_scaling_policy_configuration {
    predefined_metric_specification {
      predefined_metric_type = "ECSServiceAverageMemoryUtilization"
    }
    target_value = 70
  }
}

resource "aws_appautoscaling_policy" "warehouse_memory" {
  name               = "${local.name_prefix}-warehouse-memory"
  policy_type        = "TargetTrackingScaling"
  resource_id        = aws_appautoscaling_target.warehouse.resource_id
  scalable_dimension = aws_appautoscaling_target.warehouse.scalable_dimension
  service_namespace  = aws_appautoscaling_target.warehouse.service_namespace

  target_tracking_scaling_policy_configuration {
    predefined_metric_specification {
      predefined_metric_type = "ECSServiceAverageMemoryUtilization"
    }
    target_value = 70
  }
}