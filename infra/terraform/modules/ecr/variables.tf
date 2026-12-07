variable "project_name" {
  type    = string
  default = "smartlb-ai"
}

variable "environment" {
  type = string
}

variable "kms_key_arn" {
  type    = string
  default = ""
}

variable "tags" {
  type    = map(string)
  default = {}
}

