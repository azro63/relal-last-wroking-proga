# Test GSI endpoint - simulates Dota 2 sending game state
$testData = @{
    map = @{
        clock_time = 120
        game_time = 120
        daytime = $true
        radiant_score = 5
        dire_score = 3
        winning_team = "radiant"
    }
    players = @{
        player_0 = @{
            name = "TestPlayer1"
            team = "radiant"
            net_worth = 1500
            heroes = @("player0")
        }
    }
    heroes = @{
        player0 = @{
            name = "npc_dota_hero_pudge"
            health = 350
            health_max = 600
            mana = 200
            mana_max = 400
            level = 5
            respawn_timer = 0
            team = 2
        }
    }
} | ConvertTo-Json -Depth 10

Write-Host "Sending test GSI data to http://localhost:44444..."
Write-Host "Data: $testData"

$response = Invoke-WebRequest -Uri "http://localhost:44444" -Method POST -ContentType "application/json" -Body $testData -UseBasicParsing

Write-Host "Response: $($response.StatusCode) $($response.StatusDescription)"
