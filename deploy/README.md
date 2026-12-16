# Deploy — acesso aos apps sem Tailscale nos celulares

Uma VPS + o domínio **exemplo.com** servem os dois apps por HTTPS, sem precisar
de Tailscale nos celulares. A VPS fala com o PC de casa por Tailscale (privado).

```
Celular  ──►  https://filmes.exemplo.com  ─┐
Celular  ──►  https://musicas.exemplo.com  ─┤
                                                 ▼
                                     VPS (Caddy + HTTPS Let's Encrypt)
                                                 │  túnel Tailscale (privado)
                                                 ▼
                          PC de casa: Jellyfin :8096  +  Navidrome :4533
                          (IP Tailscale do PC: 100.x.y.z = "meu-pc")
```

Subdomínios:
- `filmes.exemplo.com` → Jellyfin (XandeFlix)
- `musicas.exemplo.com` → Navidrome (xandesound)

Arquivos: `Caddyfile.example` (modelo do proxy — copie para `Caddyfile` e preencha seus domínios/IP) e `setup-vps.sh` (instalação). **Portáveis** — servem
para qualquer VPS Ubuntu. Trocar de provedor = refazer só os passos 1–2 e reapontar o DNS.

---

## Passo 1 — Criar a VPS (Oracle Cloud Always Free)

1. Conta em https://www.oracle.com/cloud/free/ (pede cartão só para validação; região = perto de você).
2. Criar instância: **Compute → Instances → Create**.
   - Imagem: **Ubuntu 22.04**.
   - Shape: **VM.Standard.E2.1.Micro** (AMD, 1 GB — sempre disponível) *ou* **Ampere A1** (ARM, se houver capacidade).
   - Salvar a **chave SSH** (baixar a private key).
3. Anotar o **IP público** da instância.
4. Conectar: `ssh -i sua-chave.key ubuntu@IP_PUBLICO`

## Passo 2 — Abrir as portas 80 e 443 (Oracle: DOIS lugares!)

**(a) Security List da rede (VCN):** Networking → Virtual Cloud Networks → sua VCN →
Security Lists → Default → **Add Ingress Rules**: origem `0.0.0.0/0`, TCP, portas **80** e **443**.

**(b) Firewall da própria máquina (Ubuntu da Oracle vem fechado):**
```bash
sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 80 -j ACCEPT
sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 443 -j ACCEPT
sudo netfilter-persistent save
```

## Passo 3 — Instalar Tailscale + Caddy (portável)

Copie `Caddyfile` e `setup-vps.sh` para a VPS e rode:
```bash
bash setup-vps.sh
```
- Autorize a VPS na tailnet quando aparecer a URL.
- No **admin do Tailscale**, confirme que a VPS entrou e que ela pode alcançar o PC
  (`meu-pc`). Teste na VPS: `curl http://100.x.y.z:8096/System/Info/Public` (deve dar 200).

## Passo 4 — DNS no registro.br

No painel do registro.br (Zona DNS de `exemplo.com`), criar dois registros **A**:

| Nome     | Tipo | Valor            |
|----------|------|------------------|
| `filmes`  | A    | IP público da VPS |
| `musicas` | A    | IP público da VPS |

Aguardar propagar (minutos a algumas horas). O Caddy emite o HTTPS sozinho no primeiro acesso.

## Passo 5 — Apontar os apps

- **XandeFlix**: no login (ou logout→login), usar `https://filmes.exemplo.com`.
- **xandesound**: no cadastro do servidor, `baseUrl = https://musicas.exemplo.com`.
- Depois disso, pode remover o Tailscale dos **celulares** (ele fica só na VPS e no PC).

---

## Trocar de provedor (Oracle → Hetzner/DigitalOcean)

Só muda o "onde a VPS roda":
1. Criar a nova VPS Ubuntu e abrir 80/443 (no provedor novo; sem o firewall duplo da Oracle).
2. Rodar `setup-vps.sh` (idêntico).
3. Atualizar os **A records** no registro.br para o **novo IP**.
Nada muda nos apps (usam o domínio) nem no `Caddyfile`.

## Observações

- Teto de velocidade = **upload da internet de casa** (a VPS não cria banda).
- Manter Jellyfin e Navidrome **atualizados** e com **senha forte** (ficam acessíveis pela web).
- Bônus: com HTTPS válido, o **Cast remoto** volta a funcionar (a Chromecast exige cert válido).
