#!/usr/bin/env bash
# Préparation d'un nœud de travail kubeadm (Ubuntu Server 24.04 ou 26.04).
# Regroupe les étapes 1 à 4 de docs/procedure-kubeadm.md et les corrections apprises sur le premier nœud.
#
# Usage (sur le nœud de travail, en utilisateur avec sudo) :
#   bash kubeadm-worker-prepare.sh
#
# Le script NE lance PAS « kubeadm join » : la commande contient un jeton d'adhésion, à copier
# à la main depuis le nœud de contrôle (voir la fin du script).
set -euo pipefail

K8S_MINOR="v1.31"   # même version que le nœud de contrôle : ne pas changer sans mettre à jour les deux

echo "== 1. Désactivation du swap"
sudo swapoff -a
sudo sed -ri 's@^([^#].*\sswap\s.*)$@# \1@' /etc/fstab
if [ -n "$(swapon --show)" ]; then
  echo "ERREUR : le swap est encore actif" >&2
  exit 1
fi

echo "== 2. Modules noyau et paramètres réseau"
printf 'overlay\nbr_netfilter\n' | sudo tee /etc/modules-load.d/k8s.conf > /dev/null
sudo modprobe overlay
sudo modprobe br_netfilter
sudo tee /etc/sysctl.d/k8s.conf > /dev/null <<'EOF'
net.bridge.bridge-nf-call-iptables  = 1
net.bridge.bridge-nf-call-ip6tables = 1
net.ipv4.ip_forward                 = 1
EOF
sudo sysctl --system > /dev/null

echo "== 3. containerd (cgroups systemd)"
sudo apt-get update
sudo apt-get install -y containerd conntrack
sudo mkdir -p /etc/containerd
containerd config default | sudo tee /etc/containerd/config.toml > /dev/null
sudo sed -i 's/SystemdCgroup = false/SystemdCgroup = true/' /etc/containerd/config.toml
sudo systemctl restart containerd
sudo systemctl enable containerd

echo "== 4. kubelet, kubeadm, kubectl ($K8S_MINOR)"
sudo apt-get install -y apt-transport-https ca-certificates curl gpg
sudo mkdir -p -m 755 /etc/apt/keyrings
curl -fsSL "https://pkgs.k8s.io/core:/stable:/${K8S_MINOR}/deb/Release.key" | sudo gpg --dearmor --yes -o /etc/apt/keyrings/kubernetes-apt-keyring.gpg
echo "deb [signed-by=/etc/apt/keyrings/kubernetes-apt-keyring.gpg] https://pkgs.k8s.io/core:/stable:/${K8S_MINOR}/deb/ /" | sudo tee /etc/apt/sources.list.d/kubernetes.list > /dev/null
sudo apt-get update
sudo apt-get install -y kubelet kubeadm kubectl
sudo apt-mark hold kubelet kubeadm kubectl

echo "== Vérifications"
echo "swap      : $(swapon --show | wc -l) entrée(s) (attendu : 0)"
echo "modules   : $(lsmod | grep -cE '^(overlay|br_netfilter)') sur 2 (attendu : 2)"
echo "ip_forward: $(sysctl -n net.ipv4.ip_forward) (attendu : 1)"
echo "containerd: $(systemctl is-active containerd)"
kubeadm version -o short

cat <<'EOF'

Préparation terminée.

Étape suivante : sur le NŒUD DE CONTRÔLE, générer la commande d'adhésion :
    kubeadm token create --print-join-command

Copier la ligne « kubeadm join ... » affichée, puis la lancer SUR CE NŒUD, avec sudo devant :
    sudo kubeadm join 192.168.174.128:6443 --token <jeton> --discovery-token-ca-cert-hash sha256:<empreinte>

Vérifier ensuite, sur le nœud de contrôle :
    kubectl get nodes
EOF
