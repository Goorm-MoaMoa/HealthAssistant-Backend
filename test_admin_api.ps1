$token = "eyJraWQiOiJmSnJpcTZFK2FsUmhTeVdwUEMrUnY3YmttSWxjMjU2Wnp1bW5ncG1zdDAwPSIsImFsZyI6IlJTMjU2In0.eyJzdWIiOiIxNDI4ZmQ5Yy0wMDQxLTcwOWItZDM0ZC03MTE0ZmNkMTI0OTUiLCJjb2duaXRvOmdyb3VwcyI6WyJVc2VyIl0sImVtYWlsX3ZlcmlmaWVkIjp0cnVlLCJpc3MiOiJodHRwczovL2NvZ25pdG8taWRwLmFwLW5vcnRoZWFzdC0yLmFtYXpvbmF3cy5jb20vYXAtbm9ydGhlYXN0LTJfa2RZc1hPWG1SIiwiY29nbml0bzp1c2VybmFtZSI6IjE0MjhmZDljLTAwNDEtNzA5Yi1kMzRkLTcxMTRmY2QxMjQ5NSIsIm9yaWdpbl9qdGkiOiJjZTRjZThhYS02YjNiLTQyNmEtYjFmZi1kYjM2MWY0NTE5M2UiLCJhdWQiOiI2NWNobTFjdmJ2MDk5cXA3cWNncjQ5anJtcSIsImV2ZW50X2lkIjoiOGQwZGYxN2EtMWY4Yy00OWQ2LThkZTItOTQ2NTk3MWI4YzI2IiwidG9rZW5fdXNlIjoiaWQiLCJhdXRoX3RpbWUiOjE3ODQ1NTY1MzUsImV4cCI6MTc4NDU2MDEzNSwiaWF0IjoxNzg0NTU2NTM1LCJqdGkiOiJhYTg2OWUwNC03MGMwLTQ2MmEtYWIyZS04ZDdmZmUyOWNkZTUiLCJlbWFpbCI6InRlc3R1c2VyOTlAZXhhbXBsZS5jb20ifQ.fN2FEwU5tBzTgPORmTDbmFC_iW5RAgcff5THs_TvQVaNpF-z9FM_n-0n3TPyY4COExnvKcrK9WbCqwyrThHKLkXkfBwJZlhm0nYVB5trgOZH6hAIdv6eiZG_-4Bj9zf4PkH0Ubewcth571MufKGONdC3RuV_9xz3p8nD7LqmBA1T__EkUnZ9OhNwBnjgO8wg09fZdv3f2mMt-RENhzq8XFGDSWAF1NUlG-ekZFovZf79Va2HCW4cl9wQW4zu4HhRA2RssgpqXmMEdR7_9qUSXObnHekanHHi32OUcgyRtzGMH_7DSp5DdlJFpCfEAO_BlLa04aoV4RL8Wqt4V-ZBlg"
$headers = @{
    "Authorization" = "Bearer $token"
    "Content-Type" = "application/json"
}

Write-Host "1. Fetching Admin Statistics..."
$stats = Invoke-RestMethod -Uri "http://localhost:8080/api/admin/statistics" -Method Get -Headers $headers
$stats | ConvertTo-Json -Depth 5

Write-Host "`n2. Fetching All Users..."
$users = Invoke-RestMethod -Uri "http://localhost:8080/api/admin/users?page=0&size=10" -Method Get -Headers $headers
$users | ConvertTo-Json -Depth 5

$firstUserId = $users.data.content[0].userId

Write-Host "`n3. Fetching Detail for User: $firstUserId"
Invoke-RestMethod -Uri "http://localhost:8080/api/admin/users/$firstUserId" -Method Get -Headers $headers | ConvertTo-Json -Depth 5

Write-Host "`n4. Changing Status for User: $firstUserId to INACTIVE"
Invoke-RestMethod -Uri "http://localhost:8080/api/admin/users/$firstUserId/status?status=INACTIVE" -Method Put -Headers $headers | ConvertTo-Json -Depth 5

Write-Host "`n5. Fetching Detail again to verify status change..."
Invoke-RestMethod -Uri "http://localhost:8080/api/admin/users/$firstUserId" -Method Get -Headers $headers | ConvertTo-Json -Depth 5
