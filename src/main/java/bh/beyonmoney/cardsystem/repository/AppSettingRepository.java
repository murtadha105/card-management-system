package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.AppSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AppSettingRepository extends JpaRepository<AppSetting, String> {

    List<AppSetting> findAllByOrderBySettingKeyAsc();
}