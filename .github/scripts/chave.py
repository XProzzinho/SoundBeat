"""
Monta a chave de assinatura do SoundBeat a partir da frase guardada no segredo SB_CHAVE do GitHub.
A mesma frase gera sempre a mesma chave (e o mesmo certificado), então o app sempre atualiza por cima.
Nada de chave ou senha fica no repositório. Sem a frase, ninguém consegue assinar como o SoundBeat.

Uso: SB_CHAVE=... python3 chave.py saida.p12   -> imprime a senha do .p12 (derivada) e o SHA-256 do certificado
"""
import datetime, hashlib, hmac, os, sys
from cryptography import x509
from cryptography.x509.oid import NameOID
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from cryptography.hazmat.primitives.serialization import pkcs12

frase = os.environ.get("SB_CHAVE", "").strip()
if len(frase) < 16:
    sys.exit("SB_CHAVE vazio ou curto demais (use uma frase comprida)")

semente = hashlib.scrypt(frase.encode("utf-8"), salt=b"SoundBeat-assinatura-v1", n=2**15, r=8, p=1, maxmem=2**26, dklen=64)

class Sorteio:
    """gerador determinístico (HMAC-SHA256 em modo contador)"""
    def __init__(self, s): self.s = s; self.n = 0
    def bytes(self, k):
        out = b""
        while len(out) < k:
            out += hmac.new(self.s, b"bloco" + self.n.to_bytes(8, "big"), hashlib.sha256).digest(); self.n += 1
        return out[:k]
    def inteiro(self, bits): return int.from_bytes(self.bytes((bits + 7) // 8), "big") >> ((8 - bits % 8) % 8)

PEQUENOS = [p for p in range(3, 2000) if all(p % d for d in range(2, int(p ** 0.5) + 1))]

def primo_provavel(n, g):
    if any(n % p == 0 for p in PEQUENOS): return n in PEQUENOS
    d, r = n - 1, 0
    while d % 2 == 0: d //= 2; r += 1
    for _ in range(64):
        a = 2 + g.inteiro(n.bit_length() + 64) % (n - 3)
        x = pow(a, d, n)
        if x in (1, n - 1): continue
        for _ in range(r - 1):
            x = pow(x, 2, n)
            if x == n - 1: break
        else: return False
    return True

def gera_primo(bits, g, e):
    while True:
        c = g.inteiro(bits) | (3 << (bits - 2)) | 1
        if primo_provavel(c, g) and (c - 1) % e != 0: return c

g = Sorteio(semente)
e = 65537
p = gera_primo(1536, g, e)
q = gera_primo(1536, g, e)
while q == p: q = gera_primo(1536, g, e)
if p < q: p, q = q, p
d = pow(e, -1, (p - 1) * (q - 1))
chave = rsa.RSAPrivateNumbers(p, q, d, rsa.rsa_crt_dmp1(d, p), rsa.rsa_crt_dmq1(d, q), rsa.rsa_crt_iqmp(p, q),
                              rsa.RSAPublicNumbers(e, p * q)).private_key()

nome = x509.Name([x509.NameAttribute(NameOID.COUNTRY_NAME, "BR"), x509.NameAttribute(NameOID.ORGANIZATION_NAME, "GeanAlves"),
                  x509.NameAttribute(NameOID.COMMON_NAME, "SoundBeat")])
cert = (x509.CertificateBuilder().subject_name(nome).issuer_name(nome).public_key(chave.public_key())
        .serial_number(int.from_bytes(hashlib.sha256(b"serie" + semente).digest()[:16], "big") >> 1)
        .not_valid_before(datetime.datetime(2026, 12, 17, tzinfo=datetime.timezone.utc))
        .not_valid_after(datetime.datetime(2076, 12, 17, tzinfo=datetime.timezone.utc))
        .sign(chave, hashes.SHA256()))

senha = hmac.new(semente, b"senha-p12", hashlib.sha256).hexdigest()
cifra = (serialization.PrivateFormat.PKCS12.encryption_builder().kdf_rounds(50000)
         .key_cert_algorithm(pkcs12.PBES.PBESv1SHA1And3KeyTripleDESCBC).hmac_hash(hashes.SHA1()).build(senha.encode()))
open(sys.argv[1], "wb").write(pkcs12.serialize_key_and_certificates(b"soundbeat", chave, cert, None, cifra))
print(senha)
print(cert.fingerprint(hashes.SHA256()).hex().upper())
