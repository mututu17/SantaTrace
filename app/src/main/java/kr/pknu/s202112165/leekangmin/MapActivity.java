package kr.pknu.s202112165.leekangmin;

import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.graphics.BitmapFactory;
import android.graphics.Bitmap;

import android.os.Bundle;
import android.widget.*;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.*;
import com.google.android.gms.maps.*;
import com.google.android.gms.maps.model.*;

import java.util.*;


public class MapActivity extends AppCompatActivity implements OnMapReadyCallback {

    private static final int LOCATION_PERMISSION_REQUEST = 100;

    private GoogleMap mMap;
    private Button btnSetPoint;
    private View bottomBar;
    private View destinationButtonWrapper;
    private TextView txtAddressLine1;
    private TextView txtTopMessage;
    private Button btnAddDestination;
    private Button btnShowOptimalRoute;
    private FusedLocationProviderClient fusedLocationClient;

    private enum Mode {SELECT_START, SELECT_DESTINATION}

    private Mode currentMode = Mode.SELECT_START;

    private LatLng tempPoint = null;
    private Marker tempMarker = null;
    private LatLng startPoint = null;
    private Marker startMarker = null;
    private final Stack<LatLng> destinationPoints = new Stack<>();
    private Stack<Marker> destinationMarkers = new Stack<>();

    private List<Polyline> routePolylines = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_map);
        // xml파일 연동
        bottomBar = findViewById(R.id.bottomBar);
        btnSetPoint = findViewById(R.id.btnSetPoint);
        destinationButtonWrapper = findViewById(R.id.destinationButtonWrapper);
        txtAddressLine1 = findViewById(R.id.txtAddressLine1);
        txtTopMessage = findViewById(R.id.txtTopMessage);
        btnAddDestination = findViewById(R.id.btnAddDestination);
        btnShowOptimalRoute = findViewById(R.id.btnShowOptimalRoute);
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        SupportMapFragment mapFragment =
                (SupportMapFragment) getSupportFragmentManager().findFragmentById(R.id.mapFragment);
        mapFragment.getMapAsync(this);

        //뒤로가기 버튼
        setupBackButton();
        //마커 위치 확정
        btnSetPoint.setOnClickListener(v -> {
            // 출발지 확정
            if (currentMode == Mode.SELECT_START) {
                //출발지 마커, 포인트 확정
                startMarker = tempMarker;
                startPoint = tempPoint;

                currentMode = Mode.SELECT_DESTINATION;
                txtTopMessage.setText("목적지를 선택하세요!");
            }
            // 목적지 확정
            else {
                destinationMarkers.add(tempMarker);
                destinationPoints.add(tempPoint); // 확정된 목적지는 리스트에 저장

                destinationButtonWrapper.setVisibility(View.VISIBLE); //반복 여부 묻기
            }

            tempMarker = null; //임시 마커 초기화
            tempPoint = null;
            bottomBar.setVisibility(View.GONE);
            btnSetPoint.setText("이 위치를 목적지로 설정");
        });

        btnAddDestination.setOnClickListener(v -> {
            destinationButtonWrapper.setVisibility(View.GONE);
            bottomBar.setVisibility(View.VISIBLE); //목적지 확정 버튼 다시 띄우기
//          txtTopMessage.setText("목적지를 선택하세요!");
//          btnSetPoint.setText("이 위치를 목적지로 설정");
        });
        btnShowOptimalRoute.setOnClickListener(v -> {
            destinationButtonWrapper.setVisibility(View.GONE);
            showOptimalRoute();
        });
    }

    @Override
    public void onMapReady(GoogleMap googleMap) {
        mMap = googleMap;

        if (hasLocationPermission()) enableUserLocation();
        else requestLocationPermission();

        setupMapTouchListener();
    }

    private boolean hasLocationPermission() {
        // 위치 권한 확인
        return ContextCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestLocationPermission() {
        // 위치 권한 요청
        ActivityCompat.requestPermissions(
                this,
                new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                LOCATION_PERMISSION_REQUEST
        );
    }

    private void enableUserLocation() {
        // GPS 기반 현재 위치 사용
        if (!hasLocationPermission()) return;

        try {
            fusedLocationClient.getLastLocation()
                    .addOnSuccessListener(location -> {
                        if (location != null) {
                            LatLng here = new LatLng(location.getLatitude(), location.getLongitude());
                            mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(here, 17f));
                            //현재 위치를 기반으로 마커 표시
                            setStartMarker(here);
                            updateAddressUI(here);
                        }
                    });
        } catch (SecurityException ignored) {
        }
    }

    private void setupMapTouchListener() {
        // 지도 클릭 시 동작
        //모드에 따라 다른 아이콘 표시
        mMap.setOnMapClickListener(latLng -> {

            // destinationButtonWrapper가 보이면 지도 클릭 방지
            if (destinationButtonWrapper.getVisibility() == View.VISIBLE) {
                return;  // 클릭 처리 중단
            }

            int iconResId = (currentMode == Mode.SELECT_START)
                    ? R.drawable.starticon
                    : R.drawable.desticon;

            tempPoint = latLng;
            if (tempMarker == null) {
                //마커가 없다면 생성
                tempMarker = mMap.addMarker(new MarkerOptions()
                        .position(latLng)
                        .icon(getMarkerIcon(iconResId))
                        .anchor(0.5f, 1f));
            } else {
                // 이미 있다면 위치만 이동
                tempMarker.setPosition(latLng);
            }
            //바텀바 표시
            bottomBar.setVisibility(View.VISIBLE);
            //클릭한 위치의 주소 표시
            updateAddressUI(latLng);
        });
    }

    private void setStartMarker(LatLng pos) {
        // 출발지 마커 표시
        tempPoint = pos;

        if (tempMarker == null) {
            tempMarker = mMap.addMarker(new MarkerOptions()
                    .position(pos)
                    .icon(getMarkerIcon(R.drawable.starticon))
                    .anchor(0.5f, 1f));
        } else {
            tempMarker.setPosition(pos);
        }
    }
    private BitmapDescriptor getMarkerIcon(int resId) {
        // 마커 이미지 크기 변환
        Bitmap bm = BitmapFactory.decodeResource(getResources(), resId);
        Bitmap resized = Bitmap.createScaledBitmap(bm, 120, 175, false);
        return BitmapDescriptorFactory.fromBitmap(resized);
    }

    private void updateAddressUI(LatLng latLng) {
        // 주소 텍스트 업데이트
        String[] addr = getAddressFromLatLng(latLng);
        txtAddressLine1.setText(addr[0]);
    }
    // 두 좌표 사이의 거리를 미터 단위로 반환
    private double calculateDistance(LatLng p1, LatLng p2) {
        float[] results = new float[1];
        Location.distanceBetween(p1.latitude, p1.longitude, p2.latitude, p2.longitude, results);
        return results[0];
    }

    // 경로 리스트의 전체 총 거리를 계산
    private double getTotalDistance(List<LatLng> route) {
        double totalDist = 0;
        for (int i = 0; i < route.size() - 1; i++) {
            totalDist += calculateDistance(route.get(i), route.get(i + 1));
        }
        return totalDist;
    }

    // 최적 경로를 저장할 리스트와 최소 거리 변수
    private List<LatLng> bestRoute = null;
    private double minDistance = Double.MAX_VALUE;

    // TSP 알고리즘 실행 함수
    private List<LatLng> solveTSP(LatLng start, List<LatLng> destinations) {
        bestRoute = new ArrayList<>();
        minDistance = Double.MAX_VALUE;

        // 순열 생성 및 최단 거리 갱신 (재귀 함수 호출)
        // 출발지는 고정, destinations 리스트의 순서를 바꿈
        permute(new ArrayList<>(destinations), 0, start);

        // 최적의 순서(bestRoute) 앞에 출발지를 붙여서 반환
        List<LatLng> finalRoute = new ArrayList<>();
        finalRoute.add(start);
        if (bestRoute != null) {
            finalRoute.addAll(bestRoute);
        }
        return finalRoute;
    }

    // 재귀적으로 순열을 생성하여 모든 경우의 수를 확인
    private void permute(List<LatLng> arr, int k, LatLng startNode) {
        // 모든 목적지의 순서가 결정되었을 때
        if (k == arr.size()) {
            // 현재 경로: 출발지 -> 순열로 섞인 목적지들
            List<LatLng> currentRoute = new ArrayList<>();
            currentRoute.add(startNode);
            currentRoute.addAll(arr);

            // 거리 계산
            double currentDist = getTotalDistance(currentRoute);

            // 현재 경로가 지금까지 발견한 것 중 가장 짧으면 갱신
            if (currentDist < minDistance) {
                minDistance = currentDist;
                bestRoute = new ArrayList<>(arr); // 깊은 복사로 저장
            }
        } else {
            for (int i = k; i < arr.size(); i++) {
                Collections.swap(arr, i, k);
                permute(arr, k + 1, startNode);
                Collections.swap(arr, i, k); // 백트래킹 (원상복구)
            }
        }
    }

    private void clearOldRoutes() {
        for (Polyline line : routePolylines) {
            line.remove();  // 지도에서 제거
        }
        routePolylines.clear();  // 리스트 비우기
    }

    // 모든 경로가 화면에 들어오도록 카메라 이동
    private void zoomToFitRoute(List<LatLng> points) {
        if (points.isEmpty()) return;

        LatLngBounds.Builder builder = new LatLngBounds.Builder();
        for (LatLng p : points) {
            builder.include(p);
        }

        // 지도 크기 확보 후 카메라 이동
        mMap.animateCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), 150));
    }
    private void showOptimalRoute() {
        // 예외 처리
        if (startPoint == null || destinationPoints.isEmpty()) {
            Toast.makeText(this, "출발지와 목적지를 먼저 선택하세요.", Toast.LENGTH_SHORT).show();
            return;
        }

        // 연산량이 너무 많아지는 것을 방지 (목적지 9개 이상이면 경고)
        if (destinationPoints.size() > 9) {
            Toast.makeText(this, "경유지가 너무 많아 계산에 시간이 걸릴 수 있습니다.", Toast.LENGTH_LONG).show();
        }

        // 기존 경로 지우기
        clearOldRoutes();

        // 1. TSP 알고리즘을 돌려 최적의 순서로 정렬된 좌표 리스트를 받음
        // destinationPoints는 Stack이므로 List로 변환하여 전달
        List<LatLng> optimizedPath = solveTSP(startPoint, new ArrayList<>(destinationPoints));

        // 2. Polyline 그리기
        PolylineOptions options = new PolylineOptions()
                .color(0xFF0A3D7E) // 짙은 파란색
                .width(12f)
                .geodesic(true);

        for (LatLng p : optimizedPath) {
            options.add(p);
        }

        Polyline line = mMap.addPolyline(options);
        routePolylines.add(line);

        // 3. 카메라 이동
        zoomToFitRoute(optimizedPath);

        // 4. (선택사항) 실제 거리 정보 알려주기
        String distMsg = String.format(Locale.KOREA, "최적 경로안내 (총 %.2fkm)", minDistance / 1000.0);
        Toast.makeText(this, distMsg, Toast.LENGTH_SHORT).show();
    }

    private String[] getAddressFromLatLng(LatLng latLng) {
        // 위도/경도를 주소로 변환
        try {
            Geocoder geo = new Geocoder(this, Locale.KOREAN);
            List<Address> list = geo.getFromLocation(latLng.latitude, latLng.longitude, 1);
            if (list != null && !list.isEmpty()) {
                return new String[]{list.get(0).getAddressLine(0)};
            }
        } catch (Exception ignored) {
        }
        return new String[]{"주소 정보 없음"};
    }

    private void setupBackButton() {
        findViewById(R.id.btnBack).setOnClickListener(v -> {

            // 현재 지도에 마커를 찍어놓고 출발지 / 목적지로 설정 버튼이 떠있는 경우
            if (bottomBar.getVisibility() == View.VISIBLE) {
                if (tempMarker != null) { //tempMarker가 확정 안된 상태
                    tempMarker.remove(); // 지도에서 제거
                    tempMarker = null;
                    tempPoint = null;
                }
                // 이전에 확정된 마커가 있다면 그 상태로 UI 복구 (없으면 그냥 닫기)
                bottomBar.setVisibility(View.GONE);

                // 다시 목적지 추가/경로보기 버튼이 나와야 함
                if (!destinationPoints.isEmpty())
                    destinationButtonWrapper.setVisibility(View.VISIBLE);
                // else
                // 출발지는 확정됐는데 목적지가 다 취소한 경우 -> 아무것도 안 함(지도만 초기화)
                return;
            }

            // 목적지가 하나 이상 확정되어 목적지 추가/경로보기 버튼이 떠있는 경우 (마지막 목적지 취소)
            if (destinationButtonWrapper.getVisibility() == View.VISIBLE) {
                if (!destinationMarkers.isEmpty()) {
                    // 스택에서 마지막 목적지 꺼내기
                    Marker lastMarker = destinationMarkers.pop();
                    LatLng lastPoint = destinationPoints.pop();

                    // 완전히 지우지 않고, 다시 수정 가능한 tempMarker 상태로 되돌림
                    tempMarker = lastMarker;
                    tempPoint = lastPoint;

                    // UI 상태를 목적지 확정 전(임시 마커 찍힌 상태)으로 변경
                    destinationButtonWrapper.setVisibility(View.GONE);
                    bottomBar.setVisibility(View.VISIBLE);
                    btnSetPoint.setText("이 위치를 목적지로 설정");

                    // 지도 카메라를 해당 위치로 이동
                    mMap.animateCamera(CameraUpdateFactory.newLatLng(tempPoint));
                }
                return;
            }

            // 목적지 스택이 비어있고, 출발지는 확정된 상태 (출발지 확정 취소)
            if (currentMode == Mode.SELECT_DESTINATION && destinationPoints.isEmpty()) {
                // 모드 변경: 목적지 -> 출발지
                currentMode = Mode.SELECT_START;
                txtTopMessage.setText("출발지를 선택하세요!");

                // 확정된 출발지 마커를 다시 수정 가능한 tempMarker로 변경
                tempMarker = startMarker;
                tempPoint = startPoint;

                startMarker = null;
                startPoint = null;

                // UI 변경
                bottomBar.setVisibility(View.VISIBLE);
                btnSetPoint.setText("이 위치를 출발지로 설정");

                if (tempPoint != null) {
                    mMap.animateCamera(CameraUpdateFactory.newLatLng(tempPoint));
                }
                return;
            }

            // 출발지도 선택 안 된 초기 상태 -> 앱 종료
            super.getOnBackPressedDispatcher().onBackPressed(); // 또는 finish();
        });
    }

    @Override
    public void onRequestPermissionsResult(int req,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {

        super.onRequestPermissionsResult(req, permissions, grantResults);

        if (req == LOCATION_PERMISSION_REQUEST &&
                grantResults.length > 0 &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            enableUserLocation();
        } else {
            Toast.makeText(this, "위치 권한이 필요합니다.", Toast.LENGTH_SHORT).show();
        }
    }
}
