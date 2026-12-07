package smartlb.security.guardrails

import future.keywords.in

default allow = false

# Default allow if no violations
allow {
    count(violation) == 0
}

# Rule 1: Containers must run as non-root (runAsNonRoot: true)
violation[msg] {
    container := input.spec.template.spec.containers[_]
    not container.securityContext.runAsNonRoot
    msg := sprintf("Container '%v' must have securityContext.runAsNonRoot set to true", [container.name])
}

# Rule 2: Containers must have readOnlyRootFilesystem set to true
violation[msg] {
    container := input.spec.template.spec.containers[_]
    not container.securityContext.readOnlyRootFilesystem
    msg := sprintf("Container '%v' must have securityContext.readOnlyRootFilesystem set to true", [container.name])
}

# Rule 3: Containers must drop ALL capabilities
violation[msg] {
    container := input.spec.template.spec.containers[_]
    dropped := container.securityContext.capabilities.drop
    not "ALL" in dropped
    msg := sprintf("Container '%v' must drop ALL capabilities", [container.name])
}

# Rule 4: Disallow privileged containers
violation[msg] {
    container := input.spec.template.spec.containers[_]
    container.securityContext.privileged == true
    msg := sprintf("Container '%v' cannot run in privileged mode", [container.name])
}

# Rule 5: Container images must originate from approved registries
approved_registries := [
    ".amazonaws.com/",
    ".azurecr.io/",
    "gcr.io/",
    "docker.io/smartlb/",
    "smartlb-ai/"
]

violation[msg] {
    container := input.spec.template.spec.containers[_]
    image := container.image
    not image_from_approved_registry(image)
    msg := sprintf("Container '%v' image '%v' is not from an approved registry", [container.name, image])
}

image_from_approved_registry(image) {
    registry := approved_registries[_]
    contains(image, registry)
}
