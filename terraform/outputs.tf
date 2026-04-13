output "alb_dns_name" {
  value = aws_lb.main.dns_name
}

output "ecs_cluster_name" {
  value = aws_ecs_cluster.main.name
}

output "internal_domain" {
  value = local.internal_domain
}

output "ecr_product_service" {
  value = aws_ecr_repository.product_service.repository_url
}

output "ecr_shoppingcart_service" {
  value = aws_ecr_repository.shoppingcart_service.repository_url
}

output "ecr_warehouse_service" {
  value = aws_ecr_repository.warehouse_service.repository_url
}

output "ecr_cca_service" {
  value = aws_ecr_repository.cca_service.repository_url
}

output "ecr_database_node" {
  value = aws_ecr_repository.database_node.repository_url
}