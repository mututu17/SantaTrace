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
    private FusedLocationProviderClient fusedLocationClient;

    private enum Mode { SELECT_START, SELECT_DESTINATION }
    private Mode currentMode = Mode.SELECT_START;

    private Marker startMarker = null;
    private LatLng startPoint = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_map);

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        SupportMapFragment mapFragment =
                (SupportMapFragment) getSupportFragmentManager().findFragmentById(R.id.mapFragment);
        mapFragment.getMapAsync(this);

        findViewById(R.id.btnSetStartPoint).setOnClickListener(v -> confirmStartPoint());
        setupBackButton();
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestLocationPermission() {
        ActivityCompat.requestPermissions(
                this,
                new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                LOCATION_PERMISSION_REQUEST
        );
    }

    @Override
    public void onMapReady(GoogleMap googleMap) {
        mMap = googleMap;

        if (hasLocationPermission()) enableUserLocation();
        else requestLocationPermission();

        setupMapTouchListener();
    }

    private void enableUserLocation() {
        if (!hasLocationPermission()) return;

        try {
            fusedLocationClient.getLastLocation()
                    .addOnSuccessListener(location -> {
                        if (location != null) {
                            LatLng here = new LatLng(location.getLatitude(), location.getLongitude());
                            mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(here, 17f));
                            setStartMarker(here);
                        }
                    })
                    .addOnFailureListener(e ->
                            Toast.makeText(this, "위치 정보 실패", Toast.LENGTH_SHORT).show()
                    );
        } catch (SecurityException ignored) {}
    }
    // 마커 아이콘 생성
    private BitmapDescriptor getMarkerIcon(int resId) {
        Bitmap bm = BitmapFactory.decodeResource(getResources(), resId);
        Bitmap resized = Bitmap.createScaledBitmap(bm, 120, 175, false);
        return BitmapDescriptorFactory.fromBitmap(resized);
    }
    // 출발지 마커 설정
    private void setStartMarker(LatLng pos) {
        startPoint = pos;

        if (startMarker == null) {
            startMarker = mMap.addMarker(new MarkerOptions()
                    .position(pos)
                    .icon(getMarkerIcon(R.drawable.starticon))
                    .anchor(0.5f, 1f));
        } else {
            startMarker.setPosition(pos);
        }
    }
    // 주소 변환
    private String[] getAddressFromLatLng(LatLng latLng) {
        try {
            Geocoder geo = new Geocoder(this, Locale.KOREAN);
            List<Address> list = geo.getFromLocation(latLng.latitude, latLng.longitude, 1);
            if (list != null && !list.isEmpty()) {
                return new String[]{list.get(0).getAddressLine(0)};
            }
        } catch (Exception ignored) {}
        return new String[]{"주소 정보 없음"};
    }
    // 지도 클릭 처리
    private void setupMapTouchListener() {
        mMap.setOnMapClickListener(latLng -> {

            if (currentMode == Mode.SELECT_START) {
                handleStartPointSelection(latLng);
            }
            else if (currentMode == Mode.SELECT_DESTINATION) {
                handleDestinationSelection(latLng);
            }
        });
    }
    // 출발지 모드 클릭 처리

    private void handleStartPointSelection(LatLng latLng) {

        if (currentMode != Mode.SELECT_START) return;

        setStartMarker(latLng);

        String[] addr = getAddressFromLatLng(latLng);
        ((TextView) findViewById(R.id.txtAddressLine1)).setText(addr[0]);

        findViewById(R.id.bottomCard).setVisibility(View.VISIBLE);
    }

    // 출발지 확정 → 목적지 모드로 전환
    private void confirmStartPoint() {

        if (startPoint == null) {
            Toast.makeText(this, "출발지를 선택하세요.", Toast.LENGTH_SHORT).show();
            return;
        }

        currentMode = Mode.SELECT_DESTINATION;

        ((TextView) findViewById(R.id.txtTopMessage))
                .setText("목적지를 선택하세요!");

        Button btn = findViewById(R.id.btnSetStartPoint);
        btn.setText("이 위치로 목적지 설정");

        findViewById(R.id.bottomCard).setVisibility(View.GONE);
    }

    // 목적지 선택 처리
    private void handleDestinationSelection(LatLng latLng) {

        confirmDestination(latLng);
    }

    //  목적지 확정 → 목적지 버튼바 표시
    private void confirmDestination(LatLng point) {

        Marker dest = mMap.addMarker(new MarkerOptions()
                .position(point)
                .icon(getMarkerIcon(R.drawable.desticon))
                .anchor(0.5f, 1f));

        findViewById(R.id.bottomCard).setVisibility(View.GONE);
        findViewById(R.id.destinationButtonWrapper).setVisibility(View.VISIBLE);
    }

    // 뒤로가기 버튼
    private void setupBackButton() {

        findViewById(R.id.btnBack).setOnClickListener(v -> {
            if (currentMode == Mode.SELECT_DESTINATION) {

                currentMode = Mode.SELECT_START;
                ((TextView) findViewById(R.id.txtTopMessage))
                        .setText("출발지를 선택하세요!");

                findViewById(R.id.bottomCard).setVisibility(View.GONE);
                findViewById(R.id.destinationButtonWrapper).setVisibility(View.GONE);
            }
        });
    }

    //권한 결과 처리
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