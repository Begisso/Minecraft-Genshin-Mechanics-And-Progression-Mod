param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$GradleArgs
)
$jdk = Get-ChildItem -Path "$PSScriptRoot\.toolchain" -Directory -Filter "jdk-21*" -ErrorAction SilentlyContinue | Select-Object -First 1
if ($jdk) {
    $env:JAVA_HOME = $jdk.FullName
    $env:Path = "$($jdk.FullName)\bin;$env:Path"
}
& "$PSScriptRoot\gradlew.bat" @GradleArgs
exit $LASTEXITCODE
