package kr.pknu.s202112165.leekangmin;

import android.Manifest;
import android.animation.ValueAnimator;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.graphics.BitmapFactory;
import android.graphics.Bitmap;

import android.media.MediaPlayer;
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
    private ImageButton startButton;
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

    private Marker santaMarker;          // 산타 마커
    private ValueAnimator santaAnimator; // 애니메이션 담당
    private List<LatLng> currentRoutePath; // 계산된 전체 경로 좌표 리스트
    private int currentPathIndex = 0;    // 현재 이동 중인 경로의 인덱스
    private MediaPlayer mediaPlayer;
    private boolean isPaused = false;    // 일시정지 상태 확인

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
        startButton = findViewById(R.id.startButton);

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

        startButton.setOnClickListener(v -> {
            // 애니메이션이 '진행 중'이고 '일시정지 상태가 아닐 때' -> 멈춰야 함
            if (santaAnimator != null && santaAnimator.isRunning() && !isPaused) {
                santaAnimator.pause();
                if (mediaPlayer != null && mediaPlayer.isPlaying()) {
                    mediaPlayer.pause();
                }
                isPaused = true;
                startButton.setImageResource(R.drawable.play); // 멈췄으니 재생 버튼 보여주기
            }
            // '일시정지 상태'일 때 -> 다시 움직여야 함
            else if (santaAnimator != null && isPaused) {
                santaAnimator.resume();
                if (mediaPlayer != null) {
                    mediaPlayer.start();
                }
                isPaused = false;
                startButton.setImageResource(R.drawable.pause); // 움직이니 일시정지 버튼 보여주기
            }
            // 애니메이션 시작 전이거나 종료된 상태 -> 새로 시작
            else {
                showStartDeliveryDialog();
            }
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
            if (startButton.getVisibility() == View.VISIBLE) {
                return;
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

        // 연산량이 너무 많아지는 것을 방지
        if (destinationPoints.size() > 9) {
            Toast.makeText(this, "경유지가 너무 많아 계산에 시간이 걸릴 수 있습니다.", Toast.LENGTH_LONG).show();
        }

        // 기존 경로 지우기
        clearOldRoutes();

        // RouteOptimizer 객체 생성
        RouteOptimizer optimizer = new RouteOptimizer();

        // 최적 경로 계산 요청 (Stack -> List 변환해서 전달)
        List<LatLng> optimizedPath = optimizer.solveTSP(startPoint, new ArrayList<>(destinationPoints));

        currentRoutePath = optimizedPath;

        // Polyline 그리기
        PolylineOptions options = new PolylineOptions()
                .color(0xFFDC5B41)
                .width(12f)
                .geodesic(true);

        for (LatLng p : optimizedPath) {
            options.add(p);
        }

        Polyline line = mMap.addPolyline(options);
        routePolylines.add(line);

        // 카메라 이동
        zoomToFitRoute(optimizedPath);

        // 거리 정보 토스트
        String distMsg = String.format(Locale.KOREA, "최적 경로안내 (총 %.2fkm)", optimizer.getMinDistanceInKm());
        Toast.makeText(this, distMsg, Toast.LENGTH_SHORT).show();
        txtTopMessage.setText("준비 완료");
        startButton.setVisibility(View.VISIBLE);
        showStartDeliveryDialog();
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
            super.getOnBackPressedDispatcher().onBackPressed();
        });
    }
    private void showStartDeliveryDialog() {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("배달 시작") // 팝업 제목
                .setMessage("준비되셨나요? 선물을 배달하러 가요!") // 요청하신 문구
                .setCancelable(false) // 바깥을 터치해도 안 꺼지게 설정
                .setPositiveButton("확인", (dialog, which) -> {
                    // 확인 버튼 클릭 시

                    startButton.setImageResource(R.drawable.pause);
                    startSantaDelivery(currentRoutePath);
                })
                .setNegativeButton("취소", (dialog, which) -> {})
                .show();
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

    // 배달 시작 초기화 함수
    private void startSantaDelivery(List<LatLng> path) {
        if (path == null || path.size() < 2) return;

        currentRoutePath = path;
        currentPathIndex = 0;
        isPaused = false;

        // 기존 산타 마커가 있으면 제거
        if (santaMarker != null) santaMarker.remove();

        // 시작 위치에 산타 생성
        santaMarker = mMap.addMarker(new MarkerOptions()
                        .position(path.get(0))
                        .icon(getMarkerIcon(R.drawable.santaicon))
                        .anchor(0.5f, 0.5f)
                // .flat(true) 제거: 회전을 안 할 때는 눕히지 않고 세워두는 게 더 잘 보입니다.
        );
        if (mediaPlayer != null) { // 혹시 켜져있으면 초기화
            mediaPlayer.release();
        }
        // mp3 파일 로드
        mediaPlayer = MediaPlayer.create(this, R.raw.jinglebell);
        mediaPlayer.setLooping(true); // 음악이 짧으면 반복 재생
        mediaPlayer.start(); // 재생 시작

        // 첫 번째 구간 애니메이션 시작
        animatePathSegment();
    }

    // 구간별 이동 애니메이션 (수정됨)
    private void animatePathSegment() {
        // 도착했으면 종료
        if (currentPathIndex >= currentRoutePath.size() - 1) {
            startButton.setImageResource(R.drawable.gift);
            startButton.setVisibility(View.INVISIBLE);
            if (mediaPlayer != null) {
                mediaPlayer.stop();    // 정지
                mediaPlayer.release(); // 메모리 해제 (중요!)
                mediaPlayer = null;
            }
            Toast.makeText(this, "선물 배달을 완료했습니다!", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        LatLng start = currentRoutePath.get(currentPathIndex);
        LatLng end = currentRoutePath.get(currentPathIndex + 1);

        santaAnimator = ValueAnimator.ofFloat(0, 1);
        santaAnimator.setDuration(10000);
        santaAnimator.setInterpolator(new android.view.animation.LinearInterpolator());

        santaAnimator.addUpdateListener(animation -> {
            float v = animation.getAnimatedFraction();
            double lng = v * end.longitude + (1 - v) * start.longitude;
            double lat = v * end.latitude + (1 - v) * start.latitude;
            LatLng newPos = new LatLng(lat, lng);

            // 마커 위치 이동
            santaMarker.setPosition(newPos);

            // 카메라 이동 (최대 배율 유지)
            mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(newPos, 18f));
        });

        santaAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (!isPaused && currentPathIndex < currentRoutePath.size() - 1) {
                    currentPathIndex++;
                    animatePathSegment();
                }
            }
        });

        santaAnimator.start();
    }
    @Override
    protected void onDestroy() {
        super.onDestroy();
        // 앱 종료 시 음악이 켜져있으면 끄기
        if (mediaPlayer != null) {
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }
}
