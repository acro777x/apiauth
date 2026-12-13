# Apply our lab patch overlay onto the fetched upstream checkout (adopted/upstream).
# Copies ONLY our files over upstream paths (pom additions, WebSocketConfig additions, lab/*, properties).
$ErrorActionPreference = "Stop"
$here = $PSScriptRoot
$upstream = Join-Path $here "upstream"
$patch = Join-Path $here "patch"
if (-not (Test-Path $upstream)) { throw "run fetch_upstream.ps1 first" }
Copy-Item (Join-Path $patch "pom.xml") (Join-Path $upstream "pom.xml") -Force
Copy-Item (Join-Path $patch "src\main\java\com\example\websocketdemo\config\WebSocketConfig.java") `
          (Join-Path $upstream "src\main\java\com\example\websocketdemo\config\WebSocketConfig.java") -Force
Copy-Item (Join-Path $patch "src\main\java\com\example\websocketdemo\lab\*.java") `
          (Join-Path $upstream "src\main\java\com\example\websocketdemo\lab\") -Force
Copy-Item (Join-Path $patch "src\main\resources\application.properties") `
          (Join-Path $upstream "src\main\resources\application.properties") -Force
Write-Host "patch applied. Build:  cd adopted\upstream; .\mvnw.cmd package -DskipTests"
Write-Host "Run (after lab issuer up): set JWT_ISSUER/JWT_JWK_SET_URI/DPOP_ENABLED/WS_MODE, then java -jar target\websocket-demo-0.0.1-SNAPSHOT.jar --server.port=8082"
