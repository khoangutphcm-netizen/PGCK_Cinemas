package com.example.pgck2;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.ColorUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.*;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import java.text.NumberFormat;
import java.util.*;
import java.util.function.BooleanSupplier;

final class AdminStatsSection extends LinearLayout {
    private final AppCompatActivity activity;
    private final BooleanSupplier canView;
    private static final int RED=0xffff5364,TEAL=0xff49d4b6,AMBER=0xffffbf66,PURPLE=0xffb69aff,BLUE=0xff79b6ff;
    private LinearLayout results,genreRows,rankRows;
    private TextView status;
    private MaterialButton dateButton,genreButton,retryButton,sortButton,metricButton;
    private CircularProgressIndicator loading;
    private int period=1,year,month,generation,rankMetric=0,genreMetric=0;
    private boolean ascending=false,active;
    private String selectedGenre=null;
    private StatsReport report;
    private final Map<String,StatsReport.Movie> catalog=new LinkedHashMap<>();
    private final Map<String,Video> movies=new HashMap<>();
    private final List<String> genreNames=new ArrayList<>();
    private final List<StatsReport.Event> views=new ArrayList<>(),changes=new ArrayList<>(),reactions=new ArrayList<>();
    private long userCount,loadedAt;
    private final NumberFormat numbers=NumberFormat.getIntegerInstance(new Locale("vi","VN"));

    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private String n(long value){return numbers.format(value);}
    AdminStatsSection(AppCompatActivity activity, BooleanSupplier canView, Bundle state) {
        super(activity);
        this.activity = activity;
        this.canView = canView;
        setOrientation(VERTICAL);
        setPadding(0, dp(8), 0, dp(20));
        Calendar now = Calendar.getInstance(StatsReport.ZONE);
        year = now.get(Calendar.YEAR);
        month = now.get(Calendar.MONTH);
        if (state != null) {
            period = state.getInt("period", 1);
            year = state.getInt("year", year);
            month = state.getInt("month", month);
            selectedGenre = state.getString("genre");
            rankMetric = state.getInt("metric", 0);
            ascending = state.getBoolean("ascending");
            genreMetric = state.getInt("genreMetric", 0);
        }

        TextView heading = text("Hiệu quả nội dung", 23, -1);
        heading.setTypeface(null, Typeface.BOLD);
        androidx.core.view.ViewCompat.setAccessibilityHeading(heading, true);
        addView(heading);

        ChipGroup periods = chips(new String[]{"Tháng", "Năm", "Toàn bộ"},
                period == 1 ? 0 : period == 2 ? 1 : 2, index -> {
                    period = index == 0 ? 1 : index == 1 ? 2 : 0;
                    load();
                });
        addView(periods);
        LinearLayout filters = new LinearLayout(activity);
        addView(filters);
        dateButton = button("", 0xff252734, -1);
        genreButton = button("Thể loại", 0xff17302e, TEAL);
        LinearLayout.LayoutParams dateParams = new LinearLayout.LayoutParams(0, -2, 1);
        dateParams.rightMargin = dp(8);
        filters.addView(dateButton, dateParams);
        filters.addView(genreButton, new LinearLayout.LayoutParams(0, -2, 1));
        dateButton.setMinHeight(dp(48));
        genreButton.setMinHeight(dp(48));
        dateButton.setOnClickListener(v -> chooseDate());
        genreButton.setOnClickListener(v -> chooseGenre());

        LinearLayout stateRow = new LinearLayout(activity);
        stateRow.setGravity(Gravity.CENTER_VERTICAL);
        addView(stateRow);
        loading = new CircularProgressIndicator(activity);
        loading.setIndeterminate(true);
        loading.setIndicatorSize(dp(20));
        loading.setIndicatorColor(TEAL);
        stateRow.addView(loading, new LinearLayout.LayoutParams(dp(24), dp(24)));
        status = text("", 12, 0xffbbc0d0);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        stateRow.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        retryButton = button("Làm mới", 0xff252734, -1);
        retryButton.setMinHeight(dp(48));
        stateRow.addView(retryButton);
        retryButton.setOnClickListener(v -> load());

        results = column();
        addView(results);
        updateFilterLabels();
    }

    void start() {
        active = true;
        load();
    }

    void stop() {
        active = false;
        generation++;
    }

    Bundle saveFilters() {
        Bundle state = new Bundle();
        state.putInt("period", period);
        state.putInt("year", year);
        state.putInt("month", month);
        state.putString("genre", selectedGenre);
        state.putInt("metric", rankMetric);
        state.putBoolean("ascending", ascending);
        state.putInt("genreMetric", genreMetric);
        return state;
    }

    private LinearLayout column(){LinearLayout box=new LinearLayout(activity);box.setOrientation(1);return box;}
    private TextView text(String value,int size,int color){TextView t=new androidx.appcompat.widget.AppCompatTextView(activity);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setLineSpacing(dp(3),1);return t;}
    private MaterialButton button(String label,int surface,int color){MaterialButton b=new MaterialButton(activity);b.setText(label);b.setTextColor(color);b.setTextSize(12);b.setAllCaps(false);b.setCornerRadius(dp(10));b.setBackgroundTintList(ColorStateList.valueOf(surface));b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(12),0,dp(12),0);b.setInsetTop(dp(3));b.setInsetBottom(dp(3));return b;}
    private ChipGroup chips(String[] labels,int selected,java.util.function.IntConsumer changed){ChipGroup group=new ChipGroup(activity);group.setSingleSelection(true);group.setSelectionRequired(true);group.setChipSpacingHorizontal(dp(6));int[] ids=new int[labels.length];for(int i=0;i<labels.length;i++){Chip c=new Chip(activity);c.setId(View.generateViewId());ids[i]=c.getId();c.setText(labels[i]);c.setCheckable(true);c.setTextSize(12);c.setTextColor(0xfff3eef4);c.setChipBackgroundColor(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{0xff8c263b,0xff252633}));c.setChipStrokeWidth(dp(1));c.setChipStrokeColor(ColorStateList.valueOf(0xff4b3c4e));c.setEnsureMinTouchTargetSize(true);group.addView(c);}group.check(ids[selected]);group.setOnCheckedStateChangeListener((g,checked)->{if(checked.isEmpty())return;for(int i=0;i<ids.length;i++)if(checked.get(0)==ids[i]){changed.accept(i);return;}});return group;}
    private void updateFilterLabels(){dateButton.setText(period==0?"Mọi thời điểm":period==1?String.format(Locale.ROOT,"Tháng %02d / %d",month+1,year):"Năm "+year);dateButton.setEnabled(period!=0);genreButton.setText(selectedGenre==null?"Mọi thể loại ▾":selectedGenre+" ▾");}
    private MaterialAlertDialogBuilder dialog(String title){GradientDrawable surface=new GradientDrawable();surface.setColor(0xff20212f);surface.setCornerRadius(dp(24));surface.setStroke(dp(1),0xff51415c);return new MaterialAlertDialogBuilder(activity,R.style.ThemeOverlay_Cinema_Dialog).setBackground(surface).setTitle(title);}
    private void tintDialog(androidx.appcompat.app.AlertDialog dialog){TextView message=dialog.findViewById(android.R.id.message);if(message!=null)message.setTextColor(0xffd5d6e2);if(dialog.getButton(-1)!=null)dialog.getButton(-1).setTextColor(TEAL);if(dialog.getButton(-2)!=null)dialog.getButton(-2).setTextColor(0xffb9b4c9);}
    private void chooseDate(){LinearLayout body=column();body.setPadding(dp(24),0,dp(24),0);com.google.android.material.textfield.TextInputEditText input=CinemaDialogs.input(body,"Năm báo cáo",String.valueOf(year));input.setInputType(InputType.TYPE_CLASS_NUMBER);androidx.appcompat.app.AlertDialog dialog=dialog("Chọn kỳ báo cáo").setView(body).setNegativeButton("Hủy",null).setPositiveButton("Tiếp tục",null).create();dialog.show();tintDialog(dialog);dialog.getButton(-1).setOnClickListener(v->{int picked;try{picked=Integer.parseInt(input.getText().toString());}catch(Exception e){input.setError("Nhập năm hợp lệ");return;}if(picked<2000||picked>2100){input.setError("Chọn năm từ 2000 đến 2100");return;}dialog.dismiss();final int chosen=picked;if(period==1){String[] names=new String[12];for(int i=0;i<12;i++)names[i]="Tháng "+(i+1);CinemaDialogs.menu(activity,"Chọn tháng · "+chosen,names,i->{year=chosen;month=i;load();});}else{year=chosen;load();}});}
    private void chooseGenre(){TreeSet<String> names=new TreeSet<>(genreNames);for(StatsReport.Movie movie:catalog.values())names.addAll(movie.genres);List<String> options=new ArrayList<>();options.add("Mọi thể loại");options.addAll(names);CinemaDialogs.menu(activity,"Thể loại phim",options.toArray(new String[0]),i->{selectedGenre=i==0?null:options.get(i);updateFilterLabels();if(report!=null)rebuild();else load();});}
    private void load() {
        if (!active || !canView.getAsBoolean()) return;
        int token = ++generation;
        updateFilterLabels();
        report = null;
        results.removeAllViews();
        loading.setVisibility(View.VISIBLE);
        retryButton.setEnabled(false);
        status.setText("Đang tải số liệu…");
        fetch(token);
    }

    private boolean valid(int token) {
        return active && token == generation && canView.getAsBoolean();
    }

    private Query inPeriod(Query query,String field){if(period==0)return query;long[] range=StatsReport.range(period,year,month);return query.whereGreaterThanOrEqualTo(field,new Timestamp(new Date(range[0]))).whereLessThan(field,new Timestamp(new Date(range[1])));}
    private void fetch(int token){
        FirebaseFirestore db=FirebaseFirestore.getInstance();Task<QuerySnapshot> movieTask=db.collection("videos").get(Source.SERVER),genreTask=db.collection("genres").get(Source.SERVER),viewTask=inPeriod(db.collection("viewEvents"),"createdAt").get(Source.SERVER),changeTask=inPeriod(db.collection("reactionEvents"),"createdAt").get(Source.SERVER),reactionTask=db.collection("reactions").get(Source.SERVER);Task<AggregateQuerySnapshot> userTask=db.collection("users").count().get(AggregateSource.SERVER);
        Tasks.whenAllSuccess(movieTask,genreTask,viewTask,changeTask,reactionTask,userTask).addOnSuccessListener(all->{if(!valid(token))return;catalog.clear();movies.clear();genreNames.clear();views.clear();changes.clear();reactions.clear();
            for(DocumentSnapshot doc:movieTask.getResult()){Video movie=doc.toObject(Video.class);if(movie!=null){movie.setId(doc.getId());movies.put(doc.getId(),movie);catalog.put(doc.getId(),new StatsReport.Movie(doc.getId(),movie.getTitle(),movie.getGenres()));}}
            for(DocumentSnapshot doc:genreTask.getResult()){String name=doc.getString("name");if(name!=null&&!name.trim().isEmpty())genreNames.add(name.trim());}
            readEvents(viewTask.getResult(),views,"view",false);readEvents(changeTask.getResult(),changes,null,false);readEvents(reactionTask.getResult(),reactions,null,true);userCount=userTask.getResult().getCount();loadedAt=System.currentTimeMillis();rebuild();
        }).addOnFailureListener(e->{if(valid(token))failed("Chưa tải được báo cáo. Kiểm tra kết nối, quyền admin và Firestore Rules mới cho nhật ký đánh giá.");});
    }
    private void readEvents(QuerySnapshot snapshot,List<StatsReport.Event> target,String fixed,boolean current){for(DocumentSnapshot doc:snapshot){String id=doc.getString("videoId");String kind=fixed!=null?fixed:doc.getString(current?"value":"to");Timestamp time=doc.getTimestamp(current?"updatedAt":"createdAt");if(id==null||kind==null||(!current&&time==null))continue;List<String> genres=new ArrayList<>();Object raw=doc.get("genres");if(raw instanceof List)for(Object name:(List<?>)raw)if(name instanceof String)genres.add((String)name);target.add(new StatsReport.Event(id,doc.getString("title"),doc.getString("uid"),kind,time==null?0:time.toDate().getTime(),genres));}}
    private void failed(String message){loading.setVisibility(View.GONE);retryButton.setEnabled(true);status.setText("Không tải được dữ liệu");results.removeAllViews();LinearLayout box=card(RED);box.addView(text("Báo cáo chưa sẵn sàng",20,-1));box.addView(text(message,14,0xffc5b6bc));MaterialButton retry=button("Thử lại",0xff75293a,-1);box.addView(retry);retry.setOnClickListener(v->load());results.addView(wrap(box,RED));}
    private void rebuild(){report=new StatsReport(catalog,genreNames,views,changes,reactions,period,year,month,selectedGenre);loading.setVisibility(View.GONE);retryButton.setEnabled(true);status.setText("Cập nhật "+android.text.format.DateFormat.format("HH:mm",loadedAt)+" · UTC+7");render();}
    private LinearLayout card(int accent){LinearLayout content=column();content.setPadding(dp(16),dp(16),dp(16),dp(16));return content;}
    private MaterialCardView wrap(LinearLayout content,int accent){MaterialCardView card=new MaterialCardView(activity);card.setRadius(dp(14));card.setCardElevation(0);card.setCardBackgroundColor(ColorUtils.blendARGB(0xff181b27,accent,.09f));card.setStrokeWidth(dp(1));card.setStrokeColor(ColorUtils.blendARGB(0xff292c3b,accent,.3f));card.addView(content);return card;}
    private void addCard(LinearLayout content,int accent){MaterialCardView card=wrap(content,accent);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(14);results.addView(card,p);}
    private void metricRow(String[] titles,long[] values,int[] colors){LinearLayout row=new LinearLayout(activity);for(int i=0;i<2;i++){LinearLayout box=card(colors[i]);TextView value=text(n(values[i]),30,colors[i]);value.setTypeface(null,Typeface.BOLD);value.setMaxLines(1);androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(value,16,30,1,android.util.TypedValue.COMPLEX_UNIT_SP);box.addView(value);box.addView(text(titles[i],12,0xffc2c3ce));MaterialCardView card=wrap(box,colors[i]);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,1);if(i==0)p.rightMargin=dp(10);row.addView(card,p);}LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(10);results.addView(row,p);}
    private void render(){
        results.removeAllViews();metricRow(new String[]{"Lượt xem trong kỳ","Người xem trong kỳ"},new long[]{report.total.views,report.viewers.size()},new int[]{RED,BLUE});
        LinearLayout trend=card(PURPLE);trend.addView(text("Lượt xem và tương tác",20,-1));trend.addView(text(period==1?"Theo ngày trong tháng":period==2?"Theo tháng trong năm":"Theo tháng · toàn bộ thời gian",12,0xffb2afc9));LinearLayout legend=new LinearLayout(activity);trend.addView(legend);for(int i=0;i<3;i++){TextView item=text(new String[]{"● View  ","● Like mới  ","● Dislike mới"}[i],11,new int[]{RED,TEAL,AMBER}[i]);item.setPadding(0,dp(12),0,dp(8));legend.addView(item);}
        StatsTimelineView chart = new StatsTimelineView(activity, report.timeline);
        if (period == 0 && report.timeline.size() > 12) {
            HorizontalScrollView chartScroll = new HorizontalScrollView(activity);
            chartScroll.setFillViewport(true);
            chartScroll.addView(chart, new HorizontalScrollView.LayoutParams(
                    dp(52 + report.timeline.size() * 34), dp(182)));
            trend.addView(chartScroll, new LinearLayout.LayoutParams(-1, -2));
        } else {
            trend.addView(chart, new LinearLayout.LayoutParams(-1, dp(182)));
        }
        if (report.total.views + report.total.likes + report.total.dislikes == 0) {
            trend.addView(text("Chưa có hoạt động trong kỳ đã chọn.", 13, 0xffb2afc9));
        }
        MaterialButton detail = button("Chi tiết biểu đồ", 0xff30263f, 0xffd9caff);
        trend.addView(detail);
        detail.setOnClickListener(v -> showTimeline());
        addCard(trend, PURPLE);
        metricRow(new String[]{"Lượt thích mới trong kỳ","Lượt không thích mới"},new long[]{report.total.likes,report.total.dislikes},new int[]{TEAL,AMBER});
        metricRow(new String[]{"Phim hiện có · theo bộ lọc","Hồ sơ người dùng · toàn app"},new long[]{report.total.movies,userCount},new int[]{PURPLE,BLUE});
        LinearLayout current=card(TEAL);current.addView(text("ĐÁNH GIÁ ĐANG CÓ · TOÀN THỜI GIAN",11,TEAL));current.addView(text(n(report.total.activeLikes)+" thích   ·   "+n(report.total.activeDislikes)+" không thích",17,-1));current.addView(text("Theo thể loại đã chọn, độc lập với kỳ báo cáo.",12,0xffa7b9bb));addCard(current,TEAL);
        LinearLayout genres=card(BLUE);genres.addView(text("Phân bố theo thể loại",20,-1));genres.addView(text("Số phim là danh mục hiện tại, view và đánh giá mới theo kỳ.",12,0xffadb4c7));genres.addView(chips(new String[]{"Số phim","View","Like mới","Dislike mới"},genreMetric,i->{genreMetric=i;renderGenres();}));genreRows=column();genres.addView(genreRows);addCard(genres,BLUE);renderGenres();
        LinearLayout ranking=card(AMBER);ranking.addView(text("Xếp hạng nội dung",20,-1));LinearLayout selectors=new LinearLayout(activity);ranking.addView(selectors);metricButton=button("",0xff332d24,AMBER);sortButton=button("",0xff332d24,AMBER);selectors.addView(metricButton,new LinearLayout.LayoutParams(0,dp(52),1));selectors.addView(sortButton,new LinearLayout.LayoutParams(0,dp(52),1));metricButton.setOnClickListener(v->CinemaDialogs.menu(activity,"Xếp hạng theo",metricNames(),i->{rankMetric=i;renderRanking();}));sortButton.setOnClickListener(v->{ascending=!ascending;renderRanking();});rankRows=column();ranking.addView(rankRows);addCard(ranking,AMBER);renderRanking();
        LinearLayout notes=card(PURPLE);notes.addView(text("Cách đọc báo cáo",17,0xffd7c6ff));notes.addView(text("• View: tài khoản đăng nhập xem khoảng 30 giây; tối đa 1 lượt/phim/ngày UTC. Trailer không tính.\n• Like/dislike mới: số lần chuyển sang trạng thái đó trong kỳ, kể cả chuyển lại. Bỏ đánh giá: "+n(report.total.removals)+" lần.\n• Nhật ký chỉ có từ bản cập nhật này. Dữ liệu cũ chỉ xuất hiện trong ‘đánh giá đang có’.\n• Thể loại dùng danh mục hiện tại; phim đã gỡ dùng thông tin lúc ghi nhận nếu có. Phim nhiều thể loại được tính vào từng nhóm, nên tổng nhóm có thể lớn hơn tổng phim/view.\n• Thống kê tài khoản dựa trên hồ sơ Firestore. Ranh giới tháng/năm dùng UTC+7.",12,0xffb8b8ca));addCard(notes,PURPLE);
    }
    private void renderGenres(){if(report==null||genreRows==null)return;genreRows.removeAllViews();List<Map.Entry<String,StatsReport.Numbers>> rows=new ArrayList<>(report.genres.entrySet());rows.sort((a,b)->{int compared=Long.compare(genreValue(b.getValue()),genreValue(a.getValue()));return compared!=0?compared:a.getKey().compareTo(b.getKey());});long max=1;for(Map.Entry<String,StatsReport.Numbers> row:rows)max=Math.max(max,genreValue(row.getValue()));int index=0;for(Map.Entry<String,StatsReport.Numbers> entry:rows){StatsReport.Numbers value=entry.getValue();int accent=new int[]{BLUE,TEAL,PURPLE,AMBER,RED}[index++%5];LinearLayout line=column();line.setPadding(0,dp(14),0,dp(4));TextView title=text(entry.getKey()+"   "+n(genreValue(value)),14,-1);line.addView(title);LinearProgressIndicator progress=new LinearProgressIndicator(activity);progress.setMax(1000);progress.setProgress((int)(genreValue(value)*1000/max));progress.setIndicatorColor(accent);progress.setTrackColor(0xff303443);progress.setTrackCornerRadius(dp(3));line.addView(progress,new LinearLayout.LayoutParams(-1,dp(6)));line.addView(text(n(value.movies)+" phim · "+n(value.views)+" view · "+n(value.likes)+" like mới · "+n(value.dislikes)+" dislike mới",11,0xffa7aebd));line.setContentDescription(title.getText()+". "+n(value.movies)+" phim");line.setOnClickListener(v->{selectedGenre=entry.getKey();updateFilterLabels();rebuild();});genreRows.addView(line);}if(rows.isEmpty())genreRows.addView(text("Chưa có danh mục phù hợp.",13,0xffa7aebd));}
    private long genreValue(StatsReport.Numbers value){return genreMetric==0?value.movies:genreMetric==1?value.views:genreMetric==2?value.likes:value.dislikes;}
    private String[] metricNames(){return new String[]{"View trong kỳ","Like mới trong kỳ","Dislike mới trong kỳ","Like đang có","Dislike đang có"};}
    private void renderRanking(){if(report==null||rankRows==null)return;metricButton.setText(metricNames()[rankMetric]+" ▾");sortButton.setText(ascending?"Thấp → cao ↑":"Cao → thấp ↓");rankRows.removeAllViews();rankRows.addView(text(rankMetric>=3?"Đánh giá hiện tại · không giới hạn theo kỳ.":"Có cả phim 0 tương tác; thứ hạng theo kỳ và bộ lọc.",11,0xffb9ad95));List<StatsReport.Row> ranked=report.ranking(rankMetric,ascending,true);int index=0;for(StatsReport.Row row:ranked){if(index==10)break;LinearLayout line=new LinearLayout(activity);line.setGravity(Gravity.CENTER_VERTICAL);line.setPadding(0,dp(12),0,dp(12));TextView order=text(String.valueOf(++index),17,AMBER);line.addView(order,new LinearLayout.LayoutParams(dp(28),-2));ImageView poster=new ImageView(activity);poster.setScaleType(ImageView.ScaleType.CENTER_CROP);line.addView(poster,new LinearLayout.LayoutParams(dp(40),dp(58)));Video movie=movies.get(row.id);com.bumptech.glide.Glide.with(activity).load(movie==null?null:movie.getThumbnailUrl()).placeholder(R.drawable.bg_gradient_top_down).into(poster);LinearLayout info=column();info.setPadding(dp(10),0,dp(8),0);TextView title=text(row.title+(row.removed?" · đã gỡ":""),14,-1);title.setMaxLines(2);info.addView(title);info.addView(text(n(row.numbers.views)+" view · "+n(row.numbers.likes)+" like mới · "+n(row.numbers.dislikes)+" dislike mới",10,0xffb2acaa));line.addView(info,new LinearLayout.LayoutParams(0,-2,1));TextView score=text(n(row.numbers.value(rankMetric)),20,AMBER);line.addView(score);line.setOnClickListener(v->showMovie(row));rankRows.addView(line);}if(ranked.isEmpty())rankRows.addView(text("Chưa có phim phù hợp bộ lọc.",13,0xffb9ad95));}
    private void showMovie(StatsReport.Row row){StatsReport.Numbers value=row.numbers;androidx.appcompat.app.AlertDialog detail=dialog(row.title).setMessage("TRONG KỲ\n"+n(value.views)+" lượt xem\n"+n(value.likes)+" lượt thích mới\n"+n(value.dislikes)+" lượt không thích mới\n"+n(value.removals)+" lần bỏ đánh giá\n\nHIỆN TẠI\n"+n(value.activeLikes)+" thích · "+n(value.activeDislikes)+" không thích").setPositiveButton("Đóng",null).show();tintDialog(detail);}
    private void showTimeline(){List<String> lines=new ArrayList<>();for(Map.Entry<String,StatsReport.Numbers> point:report.timeline.entrySet()){StatsReport.Numbers value=point.getValue();lines.add(point.getKey()+" · "+n(value.views)+" view · "+n(value.likes)+" like mới · "+n(value.dislikes)+" dislike mới");}if(lines.isEmpty())lines.add("Chưa có dữ liệu trong kỳ.");CinemaDialogs.menu(activity,"Dữ liệu biểu đồ",lines.toArray(new String[0]),i->{});}
}
