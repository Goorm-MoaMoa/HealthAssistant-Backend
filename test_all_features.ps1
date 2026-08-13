$token = "eyJraWQiOiJmSnJpcTZFK2FsUmhTeVdwUEMrUnY3YmttSWxjMjU2Wnp1bW5ncG1zdDAwPSIsImFsZyI6IlJTMjU2In0.eyJzdWIiOiIxNDI4ZmQ5Yy0wMDQxLTcwOWItZDM0ZC03MTE0ZmNkMTI0OTUiLCJjb2duaXRvOmdyb3VwcyI6WyJVc2VyIl0sImVtYWlsX3ZlcmlmaWVkIjp0cnVlLCJpc3MiOiJodHRwczovL2NvZ25pdG8taWRwLmFwLW5vcnRoZWFzdC0yLmFtYXpvbmF3cy5jb20vYXAtbm9ydGhlYXN0LTJfa2RZc1hPWG1SIiwiY29nbml0bzp1c2VybmFtZSI6IjE0MjhmZDljLTAwNDEtNzA5Yi1kMzRkLTcxMTRmY2QxMjQ5NSIsIm9yaWdpbl9qdGkiOiJjZTRjZThhYS02YjNiLTQyNmEtYjFmZi1kYjM2MWY0NTE5M2UiLCJhdWQiOiI2NWNobTFjdmJ2MDk5cXA3cWNncjQ5anJtcSIsImV2ZW50X2lkIjoiOGQwZGYxN2EtMWY4Yy00OWQ2LThkZTItOTQ2NTk3MWI4YzI2IiwidG9rZW5fdXNlIjoiaWQiLCJhdXRoX3RpbWUiOjE3ODQ1NTY1MzUsImV4cCI6MTc4NDU2MDEzNSwiaWF0IjoxNzg0NTU2NTM1LCJqdGkiOiJhYTg2OWUwNC03MGMwLTQ2MmEtYWIyZS04ZDdmZmUyOWNkZTUiLCJlbWFpbCI6InRlc3R1c2VyOTlAZXhhbXBsZS5jb20ifQ.fN2FEwU5tBzTgPORmTDbmFC_iW5RAgcff5THs_TvQVaNpF-z9FM_n-0n3TPyY4COExnvKcrK9WbCqwyrThHKLkXkfBwJZlhm0nYVB5trgOZH6hAIdv6eiZG_-4Bj9zf4PkH0Ubewcth571MufKGONdC3RuV_9xz3p8nD7LqmBA1T__EkUnZ9OhNwBnjgO8wg09fZdv3f2mMt-RENhzq8XFGDSWAF1NUlG-ekZFovZf79Va2HCW4cl9wQW4zu4HhRA2RssgpqXmMEdR7_9qUSXObnHekanHHi32OUcgyRtzGMH_7DSp5DdlJFpCfEAO_BlLa04aoV4RL8Wqt4V-ZBlg"
$headers = @{
    "Authorization" = "Bearer $token"
    "Content-Type" = "application/json"
}

$todayDate = (Get-Date).ToString("yyyy-MM-dd")

Write-Host "1. Testing Inbody Sync (Initial)..."
$inbodyBody = @{
    measuredDate = $todayDate
    weight = 70.5
    skeletalMuscleMass = 33.2
    bodyFatPercentage = 15.5
    basalMetabolicRate = 1600
    bmi = 21.5
    memo = "Morning measurement"
} | ConvertTo-Json
Invoke-RestMethod -Uri "http://localhost:8080/api/records/inbody" -Method Post -Headers $headers -Body $inbodyBody | ConvertTo-Json -Depth 5

Write-Host "`n2. Testing Inbody Sync (Duplicate/Update for same day)..."
$inbodyBodyUpdate = @{
    measuredDate = $todayDate
    weight = 70.0
    skeletalMuscleMass = 33.5
    bodyFatPercentage = 15.0
    basalMetabolicRate = 1610
    bmi = 21.4
    memo = "Evening measurement update"
} | ConvertTo-Json
Invoke-RestMethod -Uri "http://localhost:8080/api/records/inbody" -Method Post -Headers $headers -Body $inbodyBodyUpdate | ConvertTo-Json -Depth 5

Write-Host "`n3. Testing Wearable Data Sync..."
$wearableBody = @{
    recordDate = $todayDate
    activeCalories = 800
    sleepDurationMinutes = 420
    avgHeartRate = 65
} | ConvertTo-Json
Invoke-RestMethod -Uri "http://localhost:8080/api/records/wearable/sync" -Method Post -Headers $headers -Body $wearableBody | ConvertTo-Json -Depth 5

Write-Host "`n4. Requesting Analysis..."
Invoke-RestMethod -Uri "http://localhost:8080/api/analysis/request" -Method Post -Headers $headers | ConvertTo-Json -Depth 5

Write-Host "`n5. Checking Analysis History..."
Invoke-RestMethod -Uri "http://localhost:8080/api/analysis/history" -Method Get -Headers $headers | ConvertTo-Json -Depth 5

Write-Host "`n6. Checking Latest Coaching Message..."
Invoke-RestMethod -Uri "http://localhost:8080/api/coaching/messages/latest" -Method Get -Headers $headers | ConvertTo-Json -Depth 5

Write-Host "`n7. Checking Admin Dashboard Statistics..."
Invoke-RestMethod -Uri "http://localhost:8080/api/admin/statistics" -Method Get -Headers $headers | ConvertTo-Json -Depth 5
