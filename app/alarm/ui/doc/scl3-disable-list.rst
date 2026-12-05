SCL3 알람 로그 제외 목록 운영 및 시험 결과
============================================================

과업지시서 3.1.3의 그림 10에 따라 알람 구성에 등록된 PV의 감시를 일괄 중지하거나 복원한다.
Alarm Server가 해당 PV의 구독을 중지하면 새로운 PV 경보가 Alarm Client와 Alarm Logger에 전달되지 않는다.
Logger에는 설정 변경과 비활성화 시점의 상태 전환이 기록될 수 있다. 기존 이력은 계속 조회할 수 있다.

운전 중 목록 적용과 복원
----------------------------------------

1. Phoebus의 **Applications → Alarm → Alarm Tree** 에서 대상 알람 구성을 선택한다.
   도구 모음의 **Alarm log disable list** 를 누르고 창 제목의 구성 이름을 확인한다.
   설정 권한은 기존 트리 편집과 동일하다. ``alarm_config.<구성이름>`` 권한을 정의한 곳은
   해당 권한을 사용하며, 그 외에는 ``alarm_config`` 를 사용한다.
2. **PV names to add or remove** 에 PV 이름을 한 줄에 하나씩 붙여 넣거나
   **Load text file…** 로 UTF-8 파일을 연다. 파일을 여는 단계에서는 설정을 전송하지 않는다.
   표 2·3을 적용하려면 저장소의 ``app/alarm/examples/scl3-alarm-log-disable.txt`` 를 선택한다.
   표 2의 범위를 펼친 395개와 표 3의 28개 중 ``SCL31-BL01:CM07-TT8406:TempR`` 가 겹쳐
   파일에 서로 다른 이름이 422개 있다.
3. **Add / Disable…** 을 누른다. 미리보기에서 바뀔 알람 트리 경로와 등록되지 않은 이름을 확인한다.
   이름은 대소문자를 구분하고 빈 줄과 중복 입력을 무시한다. 여러 경로에 같은 이름이 등록되어 있으면
   일치하는 모든 경로가 대상이다. **OK** 를 누르면 변경할 경로에 대해서만 설정을 보낸다.
4. **Permanently disabled PVs** 에서 현재 비활성화된 이름을 확인한다. 같은 구성을 보는 다른 클라이언트와
   상태를 공유하며, 기존 우클릭 메뉴로 영구 비활성화한 PV도 표시한다.
   시간 제한이 있는 일시 중지(shelving)는 별도로 관리한다. 일시 중지된 PV를 명시적으로 추가하면
   미리보기에 표시한 뒤 영구 비활성화로 바꾼다.
5. 복원할 때는 위쪽 목록에서 한 개 이상을 선택하고 **Use selected names → Remove / Enable… → OK** 를 누른다.
   같은 파일을 다시 열어 해당 파일의 이름만 일괄 복원할 수도 있다. 이 동작은 선택한 PV 중 영구 비활성화
   상태인 항목만 활성화한다. 원래 설정한 지연, 래치, 음성 알림, 활성화 필터는 계속 적용된다.
   복원 시 IOC가 여전히 경보 상태이면 즉시 다시 표시되고 기록될 수 있다.

전송은 PV별로 진행된다. 완료 창의 수치는 Kafka 전송을 확인한 건수이다.
중간에 오류가 발생하면 확인한 건수, 중단 경로, 이후 미전송 건수가 표시된다.
같은 구성에서 목록을 다시 열어 **Refresh list** 로 현재 상태를 확인하고 같은 입력을 다시 적용한다.
이미 목표 상태인 항목은 건너뛴다.

기존 화면에서 설정하기
----------------------------------------

소수의 PV 또는 한 계통 전체를 변경할 때는 기존 Alarm Tree에서도 작업할 수 있다.
트리에서 PV 또는 상위 컴포넌트를 선택하고 우클릭한 뒤 **Disable Alarms** 또는
**Enable Alarms** 를 누른다. 여러 항목을 선택할 수 있으며, 컴포넌트를 선택하면 하위 PV까지 적용한다.
도구 모음의 **Expand alarm tree to show disabled PVs** 버튼으로 해당 경로를 펼칠 수 있다.

Global Alarm Set 화면 연결과 서버 설정 인계
------------------------------------------------------------

저장소의 ``app/alarm/examples/global-alarm-set.bob`` 를 Display Builder에서 열고
**Alarm log disable list** 버튼을 현장의 Global Alarm Set 화면으로 복사한다.
버튼은 Phoebus에 설정한 기본 Kafka 서버와 기본 알람 구성
(``org.phoebus.applications.alarm/server``, ``org.phoebus.applications.alarm/config_name``)을 연다.
기본 구성과 현장의 SCL3 구성이 다르면 버튼 스크립트의 ``AlarmSystem.config_name`` 을
해당 구성 이름으로 지정한다. 명령행에서 직접 열 때의 예시는 다음과 같다.

.. code-block:: sh

   phoebus -resource 'alarm://localhost:9092/SCL3?app=alarm_tree&view=disable_list'

Alarm Logger의 ``bootstrap.servers`` 와 ``alarm_topics`` 에는 각각 같은 Kafka 서버와 대상 구성을
지정한다. Alarm Log Table에서 설정 전후 시간대의 상태 이력과 설정 이력을 확인한다.
제외 목록은 기존 Kafka 알람 구성에 저장되므로 새 서비스나 별도의 목록 동기화 작업이 필요하지 않다.

현장 설정 인계 시 변경을 확인한 뒤 ``services/alarm-server`` 디렉터리에서 실제 서버 주소와
구성 이름을 사용해 현재 구성을 XML로 내보낸다. Kafka 인증을 사용하는 곳은 기존
``-kafka_properties`` 설정도 함께 사용한다.

.. code-block:: sh

   ./alarm-server.sh -server localhost:9092 -config SCL3 -export SCL3-after.xml

격리 환경 검증 (2026-12-05)
----------------------------------------

별도의 EPICS soft IOC, Kafka 3.6.2, 이 저장소의 Alarm Server와 Alarm Logger,
Elasticsearch 7.17.5를 사용했다. ``scl3test`` 구성의 서로 다른 구역에 대상
``SCL3TEST:LISTED`` 와 비교용 ``SCL3TEST:CONTROL`` 을 등록하고 두 레코드에
같은 값 변화(0 → 10, HIHI 5)를 주었다. 표의 값은 각 자극으로 Elasticsearch 상태 인덱스에
추가된 MAJOR 건수이다.

.. list-table::
   :header-rows: 1

   * - 시험 구간
     - 대상 PV
     - 비교용 PV
   * - 두 PV 모두 활성화
     - 1
     - 1
   * - 대상 PV만 목록에 추가
     - 0
     - 1
   * - 대상 PV를 목록에서 제거
     - 1
     - 1

실제 Alarm Tree에서 중복 이름과 미등록 이름을 함께 입력해 대상 경로를 확인했다.
새 클라이언트에서 저장된 목록을 읽고 복원했다. 대상 PV의 설정 이력에도
``enabled=false`` 와 ``enabled=true`` 가 순서대로 저장됐다.
Kafka의 PV별 알림 토픽에서도 제외 중에는 비교용 PV만 MAJOR 알림을 보냈고, 복원 후에는 두 PV 모두 알림을 보냈다.
Global Alarm Set 예제의 버튼 스크립트로 창을 열어 두 PV를 일괄 비활성화하고 새 클라이언트에서 두 PV를 일괄 복원했다.
두 PV를 함께 비활성화한 시점에 Alarm Server로 내보낸 시험 설정은
``app/alarm/examples/scl3test-disabled.xml`` 에 있다. 현장 설정 파일은 실제 운영 구성에서
앞의 내보내기 명령으로 생성한다.
