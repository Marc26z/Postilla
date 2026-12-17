# R8 diagnostics and safe recovery

The staging and release workflows record the exact commit, run, attempt, APK and mapping SHA-256, and the R8 map identifier when available. Staging also records the signed APK digest and links it to the unsigned input. Artifacts expire after 90 days; download encrypted artifacts to durable storage before expiry. No plaintext mapping is uploaded to this public repository.

## Enable encrypted retention

On a trusted owner-controlled computer, generate a dedicated RSA certificate and private key (independent of APK signing, Nostr and Bitcoin):

```sh
umask 077
openssl req -x509 -newkey rsa:3072 -sha256 -days 3650 \
  -subj '/CN=Postilla R8 diagnostics' \
  -keyout postilla-r8-private.pem -out postilla-r8-public.pem
```

Keep the password-protected private key and its backup offline. Configure only the contents of postilla-r8-public.pem as repository Actions variable POSTILLA_R8_RECIPIENT_CERT_PEM. Never upload the private key. The build warns and records mapping_retained=no if the public certificate is absent. Invalid configured certificates fail the archive step rather than uploading plaintext. With the variable configured, the workflow stores a CMS AES-256-GCM encrypted mapping plus nonsecret provenance. Download and back up the encrypted archive before expiry.

Decrypt locally after verifying provenance and encrypted digest:

```sh
openssl cms -decrypt -binary -inform DER -in mapping.cms \
  -recip postilla-r8-public.pem -inkey postilla-r8-private.pem -out mapping.txt
```

Verify the plaintext SHA-256 against provenance, then use R8 Retrace with the exact report mapping ID. Never post raw private crash data or mapping files to public issues.

## Preview safe-start smoke test

Open Settings > Test safe startup (Preview). This opens the actual native recovery screen through a separate version-scoped local test marker, not a real crash. Retry normal startup, verify accounts and settings, repeat offline, and check closing/reopening remains in recovery until explicit retry. The report-copy control is enabled only if an actual report exists. Do not generate fake crash reports. The automatic two-fatal-crash latch is independently covered by JVM state tests; a UI smoke test does not prove end-to-end fatal-handler execution.

## Network cleanup

The notification service already dispatches client shutdown to a background thread. The shared HttpClientFactory now also guards main-thread calls; off-main callers retain synchronous ordering. Do not change signer or wallet sessions during activity teardown. Device regression: close/reopen, change account and verify background NIP-17 delivery.
