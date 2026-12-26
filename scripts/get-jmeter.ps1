$ErrorActionPreference='Stop'
Set-Location (Split-Path $PSScriptRoot)
$base='https://archive.apache.org/dist/jmeter/binaries/apache-jmeter-5.6.3.zip'
[void](New-Item -ItemType Directory -Force .local)
if (Test-Path .local/apache-jmeter-5.6.3/bin/ApacheJMeter.jar) { return }
curl.exe -fLsS --retry 2 --max-time 600 $base -o .local/jm.zip
if ($LASTEXITCODE) { throw 'JMeter download failed' }
$expected='387fadca903ee0aa30e3f2115fdfedb3898b102e6b9fe7cc3942703094bd2e65b235df2b0c6d0d3248e74c9a7950a36e42625fd74425368342c12e40b0163076'
if ((Get-FileHash .local/jm.zip -Algorithm SHA512).Hash -ne $expected) {throw 'JMeter checksum mismatch'}
tar.exe -xf .local/jm.zip -C .local
if ($LASTEXITCODE) { throw 'Extraction failed' }
