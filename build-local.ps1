$ErrorActionPreference = 'Stop'
Push-Location -LiteralPath $PSScriptRoot
try {
    # 随源码附带的API及编译依赖仅用于编译，不打入插件。
    [xml]$projectPom = Get-Content -LiteralPath 'pom.xml' -Raw
    $pluginVersion = [string]$projectPom.project.version
    $work = Join-Path $PSScriptRoot ('target/local-' + [guid]::NewGuid().ToString('N'))
    $classes = Join-Path $work 'classes'
    New-Item -ItemType Directory -Path $classes -Force | Out-Null
    $sources = Get-ChildItem -LiteralPath 'src/main/java' -Filter '*.java' -Recurse -File
    $classpath = (Get-ChildItem -LiteralPath 'dependencies' -Filter '*.jar' -File | ForEach-Object { $_.FullName.Replace('\','/') }) -join ';'
    $arguments = @('--release', '25', '-encoding', 'UTF-8', '-cp', ('"' + $classpath + '"'), '-d', ('"' + $classes.Replace('\','/') + '"'))
    $arguments += $sources | ForEach-Object { '"' + $_.FullName.Replace('\','/') + '"' }
    $argFile = Join-Path $work 'javac.args'
    [IO.File]::WriteAllLines($argFile, $arguments, [Text.UTF8Encoding]::new($false))
    & javac ('@' + $argFile)
    if ($LASTEXITCODE -ne 0) { throw 'Java编译失败' }
    Get-ChildItem -LiteralPath 'src/main/resources' -Force | Copy-Item -Destination $classes -Recurse
    $descriptor = Join-Path $classes 'plugin.yml'
    $text = (Get-Content -LiteralPath $descriptor -Raw).Replace('${project.version}', $pluginVersion)
    [IO.File]::WriteAllText($descriptor, $text, [Text.UTF8Encoding]::new($false))
    $output = Join-Path $PSScriptRoot 'target/WanderingTrader-local.jar'
    & jar --create --file $output -C $classes .
    if ($LASTEXITCODE -ne 0) { throw 'JAR打包失败' }
    Write-Output "编译完成：$output；此入口不运行自动测试，Maven入口为 mvn clean package。"
} finally { Pop-Location }
