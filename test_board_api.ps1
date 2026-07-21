$token = "eyJraWQiOiJmSnJpcTZFK2FsUmhTeVdwUEMrUnY3YmttSWxjMjU2Wnp1bW5ncG1zdDAwPSIsImFsZyI6IlJTMjU2In0.eyJzdWIiOiIxNDI4ZmQ5Yy0wMDQxLTcwOWItZDM0ZC03MTE0ZmNkMTI0OTUiLCJjb2duaXRvOmdyb3VwcyI6WyJVc2VyIl0sImVtYWlsX3ZlcmlmaWVkIjp0cnVlLCJpc3MiOiJodHRwczovL2NvZ25pdG8taWRwLmFwLW5vcnRoZWFzdC0yLmFtYXpvbmF3cy5jb20vYXAtbm9ydGhlYXN0LTJfa2RZc1hPWG1SIiwiY29nbml0bzp1c2VybmFtZSI6IjE0MjhmZDljLTAwNDEtNzA5Yi1kMzRkLTcxMTRmY2QxMjQ5NSIsIm9yaWdpbl9qdGkiOiJjZTRjZThhYS02YjNiLTQyNmEtYjFmZi1kYjM2MWY0NTE5M2UiLCJhdWQiOiI2NWNobTFjdmJ2MDk5cXA3cWNncjQ5anJtcSIsImV2ZW50X2lkIjoiOGQwZGYxN2EtMWY4Yy00OWQ2LThkZTItOTQ2NTk3MWI4YzI2IiwidG9rZW5fdXNlIjoiaWQiLCJhdXRoX3RpbWUiOjE3ODQ1NTY1MzUsImV4cCI6MTc4NDU2MDEzNSwiaWF0IjoxNzg0NTU2NTM1LCJqdGkiOiJhYTg2OWUwNC03MGMwLTQ2MmEtYWIyZS04ZDdmZmUyOWNkZTUiLCJlbWFpbCI6InRlc3R1c2VyOTlAZXhhbXBsZS5jb20ifQ.fN2FEwU5tBzTgPORmTDbmFC_iW5RAgcff5THs_TvQVaNpF-z9FM_n-0n3TPyY4COExnvKcrK9WbCqwyrThHKLkXkfBwJZlhm0nYVB5trgOZH6hAIdv6eiZG_-4Bj9zf4PkH0Ubewcth571MufKGONdC3RuV_9xz3p8nD7LqmBA1T__EkUnZ9OhNwBnjgO8wg09fZdv3f2mMt-RENhzq8XFGDSWAF1NUlG-ekZFovZf79Va2HCW4cl9wQW4zu4HhRA2RssgpqXmMEdR7_9qUSXObnHekanHHi32OUcgyRtzGMH_7DSp5DdlJFpCfEAO_BlLa04aoV4RL8Wqt4V-ZBlg"
$headers = @{
    "Authorization" = "Bearer $token"
    "Content-Type" = "application/json"
}

Write-Host "1. Testing Notice GET (Should be 200 OK)..."
Invoke-RestMethod -Uri "http://localhost:8080/api/notices" -Method Get -Headers $headers | ConvertTo-Json -Depth 5

Write-Host "`n2. Testing Inquiry POST (Should be 200 OK)..."
$inquiryBody = @{
    title = "I have a question about my diet"
    content = "Can I eat pizza on cheat day?"
} | ConvertTo-Json
$inquiryResponse = Invoke-RestMethod -Uri "http://localhost:8080/api/inquiries" -Method Post -Headers $headers -Body $inquiryBody
$inquiryResponse | ConvertTo-Json -Depth 5

$inquiryId = $inquiryResponse.data.inquiryId

Write-Host "`n3. Testing Inquiry GET ME (Should be 200 OK)..."
Invoke-RestMethod -Uri "http://localhost:8080/api/inquiries/me" -Method Get -Headers $headers | ConvertTo-Json -Depth 5

Write-Host "`n4. Testing Notice POST as Admin (Should be 200 OK because we granted SUPER_ADMIN)..."
$noticeBody = @{
    title = "System Maintenance Notice"
    content = "We will have maintenance tomorrow at 2 AM."
} | ConvertTo-Json
$noticeResponse = Invoke-RestMethod -Uri "http://localhost:8080/api/notices" -Method Post -Headers $headers -Body $noticeBody
$noticeResponse | ConvertTo-Json -Depth 5

Write-Host "`n5. Testing Inquiry Comment POST as Admin (Should be 200 OK)..."
$commentBody = @{
    content = "Yes, but keep it to one slice!"
} | ConvertTo-Json
Invoke-RestMethod -Uri "http://localhost:8080/api/inquiries/$inquiryId/comments" -Method Post -Headers $headers -Body $commentBody | ConvertTo-Json -Depth 5

Write-Host "`n6. Checking Inquiry Status (Should be ANSWERED)..."
Invoke-RestMethod -Uri "http://localhost:8080/api/inquiries/me" -Method Get -Headers $headers | ConvertTo-Json -Depth 5

