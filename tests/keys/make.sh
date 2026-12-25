#!/bin/sh
# Make the keys and certificates that the tests of TLS use. They are worth nothing outside of the tests.
set -eu
cd "$(dirname "$0")"
rm -f ./*.pem ./*.der
key() { openssl genpkey -quiet -algorithm EC -pkeyopt ec_paramgen_curve:P-256 -out "$1.key.pem"; }
# sign NAME SUBJECT EXTENSIONS ISSUER FROM UNTIL
sign() {
    openssl req -new -key "$1.key.pem" -subj "$2" -out tmp.csr
    printf '%b' "$3" > tmp.ext
    openssl x509 -req -in tmp.csr -extfile tmp.ext -CA "$4.pem" -CAkey "$4.key.pem" -not_before "$5" -not_after "$6" -out "$1.pem" 2> /dev/null
}
LONG="20250101000000Z 21240101000000Z"
SERVER='basicConstraints=critical,CA:FALSE\nkeyUsage=critical,digitalSignature\nextendedKeyUsage=serverAuth\nsubjectAltName='
key ca
openssl req -x509 -key ca.key.pem -subj "/C=ID/O=Azzroid tests/CN=Test authority" -addext "keyUsage=critical,keyCertSign,cRLSign" -not_before 20250101000000Z -not_after 21240101000000Z -out ca.pem
key middle; sign middle "/C=ID/O=Azzroid tests/CN=Test middle" 'basicConstraints=critical,CA:TRUE,pathlen:0\nkeyUsage=critical,keyCertSign\n' ca $LONG
key server; sign server "/CN=localhost" "${SERVER}DNS:localhost,DNS:*.wild.test,IP:127.0.0.1,IP:::1\n" middle $LONG
openssl genpkey -quiet -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out rsa.key.pem; sign rsa "/CN=localhost" "${SERVER}DNS:localhost,IP:127.0.0.1\n" middle $LONG
key other; sign other "/CN=localhost" "${SERVER}DNS:other.test\n" middle $LONG
key expired; sign expired "/CN=localhost" "${SERVER}DNS:localhost,IP:127.0.0.1\n" middle 20240101000000Z 20250101000000Z
# An authority in the middle that may sign lists, but no certificates.
key lists; sign lists "/C=ID/O=Azzroid tests/CN=Test lists" 'basicConstraints=critical,CA:TRUE\nkeyUsage=critical,cRLSign\n' ca $LONG
key stray; sign stray "/CN=localhost" "${SERVER}DNS:localhost,IP:127.0.0.1\n" lists $LONG
key mute; sign mute "/CN=localhost" 'basicConstraints=critical,CA:FALSE\nkeyUsage=critical,keyAgreement\nextendedKeyUsage=serverAuth\nsubjectAltName=DNS:localhost,IP:127.0.0.1\n' middle $LONG
key client; sign client "/CN=A client" 'basicConstraints=critical,CA:FALSE\nkeyUsage=critical,digitalSignature\nextendedKeyUsage=clientAuth\n' ca $LONG
key own; openssl req -x509 -key own.key.pem -subj "/CN=localhost" -addext "subjectAltName=DNS:localhost,IP:127.0.0.1" -not_before 20250101000000Z -not_after 21240101000000Z -out own.pem
for n in server rsa other expired mute; do cat middle.pem >> $n.pem; done
cat lists.pem >> stray.pem
for n in ca server client rsa; do openssl x509 -in $n.pem -outform DER -out $n.der; openssl pkcs8 -topk8 -nocrypt -in $n.key.pem -outform DER -out $n.key.der; done
rm -f tmp.*
python3 java.py
