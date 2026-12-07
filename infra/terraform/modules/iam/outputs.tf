output "eks_cluster_role_arn" {
  value = aws_iam_role.eks_cluster.arn
}

output "eks_nodes_role_arn" {
  value = aws_iam_role.eks_nodes.arn
}

output "backend_irsa_role_arn" {
  value = length(aws_iam_role.backend_irsa) > 0 ? aws_iam_role.backend_irsa[0].arn : ""
}

output "alb_controller_role_arn" {
  value = length(aws_iam_role.alb_controller) > 0 ? aws_iam_role.alb_controller[0].arn : ""
}

