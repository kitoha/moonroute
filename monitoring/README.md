# 모니터링

서버는 막차 계산이 끝날 때마다 JSON 로그를 한 줄 남깁니다. Google Cloud가 이 로그를 지표로 바꾸고, Grafana Cloud가 그 지표를 읽어 화면에 보여줍니다. 서버에 에이전트나 지표 전송 기능을 두지 않아 메모리를 더 쓰지 않습니다.

```
Cloud Run ── 로그, 기본 지표 ──> Google Cloud ── 조회 ──> Grafana Cloud
```

| 파일 | 내용 |
| --- | --- |
| `log-metrics/*.yaml` | 로그를 지표로 바꾸는 설정 |
| `dashboard.json` | Grafana 화면 |

## 계산 로그

| 항목 | 뜻 |
| --- | --- |
| `outcome` | 계산 결과. `DONE`, `FAILED`, `CALCULATION_BUSY` 등 |
| `totalMs` | 전체 시간 |
| `waitMs` | 계산 순서를 기다린 시간 |
| `heapUsedMb` | 끝난 순간의 힙 사용량 |

이름, 집, 모임 코드는 넣지 않습니다.

배포 이미지는 JSON으로, 로컬 실행은 일반 글자로 로그를 남깁니다.

## 설정

**1. 로그 지표 만들기**

만든 뒤에 들어온 로그부터 집계되므로 배포 전에 실행합니다. Cloud Run 서비스 이름은 `moonroute`여야 합니다.

```bash
cd monitoring
for file in log-metrics/*.yaml; do
  gcloud logging metrics create "$(basename "$file" .yaml)" --config-from-file="$file"
done
```

**2. 읽기 전용 계정 만들기**

```bash
PROJECT=<프로젝트 ID>
gcloud services enable monitoring.googleapis.com cloudresourcemanager.googleapis.com
gcloud iam service-accounts create grafana-reader
gcloud projects add-iam-policy-binding "$PROJECT" \
  --member="serviceAccount:grafana-reader@$PROJECT.iam.gserviceaccount.com" \
  --role=roles/monitoring.viewer
```

이 계정의 JSON 키를 만들어 Grafana에 넣고, 내려받은 파일은 지웁니다. 키를 저장소에 올리지 않습니다.

**3. Grafana Cloud 연결**

1. Connections에서 Google Cloud Monitoring 데이터 소스를 추가하고 JSON 키를 넣습니다.
2. Dashboards > New > Import에서 `dashboard.json`을 올립니다.
3. 화면 위쪽에서 데이터 소스를 고르고 프로젝트 ID를 적습니다.

**4. 알림**

| 조건 | 뜻 |
| --- | --- |
| `out_of_memory_kills`가 1 이상 | 메모리 부족으로 서버가 종료됨 |
| `last_train_calculations`의 `CALCULATION_BUSY`가 1 이상 | 계산이 몰려 사용자를 돌려보냄 |
| `last_train_calculations`의 `FAILED`가 10분에 5건 이상 | 계산 실패가 반복됨 |

요청이 없으면 지표도 없으므로 데이터가 없을 때는 정상으로 처리합니다.

Google Cloud Monitoring은 읽어 간 시계열 수로 요금을 매기고 매달 100만 개까지 무료입니다. 알림 확인 주기는 5분으로 두고 화면 자동 새로고침은 끕니다.
