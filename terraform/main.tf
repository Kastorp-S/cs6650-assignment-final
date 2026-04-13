data "aws_availability_zones" "available" {
  state = "available"
}

locals {
  name_prefix     = "${var.project_name}-${var.environment}"
  internal_domain = "${local.name_prefix}.local"

  common_tags = {
    Project     = var.project_name
    Environment = var.environment
    ManagedBy   = "Terraform"
    Course      = "CS6650"
    Assignment  = "5"
  }
}