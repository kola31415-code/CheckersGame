use jni::objects::{JClass, JString};
use jni::sys::jint;
use jni::JNIEnv;

const BOARD_CELLS: usize = 64;

fn evaluate(board: &str, perspective: i32) -> i32 {
    if board.len() != BOARD_CELLS || !(perspective == 1 || perspective == -1) { return 0; }
    let mut score = 0_i32;
    for (index, piece) in board.bytes().enumerate() {
        let row = (index / 8) as i32;
        let col = (index % 8) as i32;
        let (side, mut value) = match piece {
            b'w' => (1, 100), b'b' => (-1, 100),
            b'W' => (1, 320), b'B' => (-1, 320),
            b'.' => continue, _ => return 0,
        };
        if piece == b'w' { value += (6 - row) * 3; }
        if piece == b'b' { value += (row - 1) * 3; }
        if (2..=5).contains(&row) && (2..=5).contains(&col) { value += 4; }
        score += side * value;
    }
    score * perspective
}

#[no_mangle]
pub extern "system" fn Java_com_checkersgame_RustCheckers_nativeEvaluate(
    mut env: JNIEnv, _class: JClass, board: JString, perspective: jint,
) -> jint {
    let text: String = match env.get_string(&board) { Ok(value) => value.into(), Err(_) => return 0 };
    evaluate(&text, perspective)
}

#[cfg(test)]
mod tests {
    use super::evaluate;
    #[test] fn evaluates_material_from_both_sides() {
        let board = "w...............................................................";
        assert_eq!(evaluate(board, 1), 118);
        assert_eq!(evaluate(board, -1), -118);
    }
    #[test] fn rejects_invalid_board() { assert_eq!(evaluate("invalid", 1), 0); }
}


#[derive(Clone, Copy)]
struct MoveStep { to: usize, victim: usize }

fn inside(row: i32, col: i32) -> bool { (0..8).contains(&row) && (0..8).contains(&col) }
fn dirs() -> [(i32, i32); 4] { [(-1,-1),(-1,1),(1,-1),(1,1)] }

fn jumps(board: &[i8; 64], pos: usize, piece: i8, visited: &[bool;64],
          captured: &[bool;64], backward: bool) -> Vec<MoveStep> {
    let row=(pos/8) as i32; let col=(pos%8) as i32;
    let mut out=Vec::new();
    if piece.abs()==1 {
        for (dr,dc) in dirs() {
            if !backward && dr != -(piece.signum() as i32) { continue; }
            let vr=row+dr; let vc=col+dc; let tr=row+2*dr; let tc=col+2*dc;
            if !inside(vr,vc)||!inside(tr,tc) {continue;}
            let victim=(vr*8+vc) as usize; let target=(tr*8+tc) as usize;
            if board[victim]*piece<0 && !captured[victim] && board[target]==0 && !visited[target] {
                out.push(MoveStep{to:target,victim});
            }
        }
    } else {
        for (dr,dc) in dirs() {
            let (mut r,mut c)=(row+dr,col+dc);
            while inside(r,c) && board[(r*8+c) as usize]==0 {r+=dr;c+=dc;}
            if !inside(r,c) {continue;}
            let victim=(r*8+c) as usize;
            if board[victim]*piece>=0 || captured[victim] {continue;}
            r+=dr;c+=dc;
            while inside(r,c) && board[(r*8+c) as usize]==0 {
                let target=(r*8+c) as usize;
                if !visited[target] {out.push(MoveStep{to:target,victim});}
                r+=dr;c+=dc;
            }
        }
    }
    out
}

fn capture_search(board: [i8;64], pos: usize, start: usize, piece: i8,
                  path: &mut Vec<usize>, victims: &mut Vec<usize>,
                  visited: [bool;64], captured: [bool;64],
                  backward: bool, turkish: bool, promotion_continues: bool,
                  out: &mut Vec<(usize,Vec<usize>,Vec<usize>)>) {
    let options=jumps(&board,pos,piece,&visited,&captured,backward);
    if options.is_empty() {
        if !path.is_empty() {out.push((start,path.clone(),victims.clone()));}
        return;
    }
    for jump in options {
        let mut next=board;
        next[pos]=0;
        if !turkish {next[jump.victim]=0;}
        let mut moved=piece;
        let row=jump.to/8;
        let crowned=piece.abs()==1 && ((piece>0 && row==0)||(piece<0 && row==7));
        if crowned && promotion_continues {moved*=2;}
        next[jump.to]=moved;
        let mut next_visited=visited; next_visited[jump.to]=true;
        let mut next_captured=captured; next_captured[jump.victim]=true;
        path.push(jump.to); victims.push(jump.victim);
        if crowned && !promotion_continues {
            out.push((start,path.clone(),victims.clone()));
        } else {
            capture_search(next,jump.to,start,moved,path,victims,next_visited,next_captured,
                backward,turkish,promotion_continues,out);
        }
        path.pop(); victims.pop();
    }
}

fn legal_moves(board: &[i8;64], turn: i8, flags: i32) -> Vec<(usize,Vec<usize>,Vec<usize>)> {
    let mandatory=flags&1!=0;
    let backward=flags&2!=0;
    let turkish=flags&4!=0;
    let promotion_continues=flags&8!=0;
    let majority=flags&16!=0;
    let mut captures=Vec::new();
    for pos in 0..64 {
        let piece=board[pos];
        if piece*turn<=0 {continue;}
        let mut visited=[false;64]; visited[pos]=true;
        capture_search(*board,pos,pos,piece,&mut Vec::new(),&mut Vec::new(),visited,[false;64],
            backward,turkish,promotion_continues,&mut captures);
    }
    if majority && !captures.is_empty() {
        let max=captures.iter().map(|m|m.2.len()).max().unwrap_or(0);
        captures.retain(|m|m.2.len()==max);
    }
    if mandatory && !captures.is_empty() {return captures;}
    let mut normal=Vec::new();
    for pos in 0..64 {
        let piece=board[pos]; if piece*turn<=0 {continue;}
        let row=(pos/8) as i32; let col=(pos%8) as i32;
        if piece.abs()==1 {
            let dr=if piece>0 {-1} else {1};
            for dc in [-1,1] {
                let r=row+dr; let c=col+dc;
                if inside(r,c) {let to=(r*8+c) as usize;if board[to]==0 {normal.push((pos,vec![to],vec![]));}}
            }
        } else {
            for (dr,dc) in dirs() {
                let (mut r,mut c)=(row+dr,col+dc);
                while inside(r,c) {
                    let to=(r*8+c) as usize;if board[to]!=0 {break;}
                    normal.push((pos,vec![to],vec![]));r+=dr;c+=dc;
                }
            }
        }
    }
    if !mandatory {normal.extend(captures);}
    normal
}

fn decode_board(text: &str) -> Option<[i8;64]> {
    if text.len()!=64 {return None;}
    let mut board=[0_i8;64];
    for (i,ch) in text.bytes().enumerate() {
        board[i]=match ch {b'.'=>0,b'w'=>1,b'b'=>-1,b'W'=>2,b'B'=>-2,_=>return None};
    }
    Some(board)
}

fn encode_moves(board: &str, turn: i32, flags: i32) -> String {
    if turn!=1 && turn != -1 {return String::new();}
    let Some(decoded)=decode_board(board) else {return String::new();};
    legal_moves(&decoded,turn as i8,flags).iter().map(|(from,path,victims)| {
        let p=path.iter().map(|v|v.to_string()).collect::<Vec<_>>().join(",");
        let v=victims.iter().map(|v|v.to_string()).collect::<Vec<_>>().join(",");
        format!("{}|{}|{}",from,p,v)
    }).collect::<Vec<_>>().join(";")
}

#[no_mangle]
pub extern "system" fn Java_com_checkersgame_RustCheckers_nativeLegalMoves(
    mut env: JNIEnv, _class: JClass, board: JString, turn: jint, flags: jint,
) -> jni::sys::jstring {
    let text: String = match env.get_string(&board) {Ok(value)=>value.into(),Err(_)=>return std::ptr::null_mut()};
    match env.new_string(encode_moves(&text,turn,flags)) {
        Ok(value)=>value.into_raw(),Err(_)=>std::ptr::null_mut()
    }
}


#[cfg(test)]
mod move_tests {
    use super::{legal_moves, decode_board};
    #[test]
    fn initial_position_has_seven_moves_for_white() {
        let mut board=[0_i8;64];
        for row in 0..3 { for col in 0..8 { if (row+col)%2==1 {board[row*8+col]=-1;} } }
        for row in 5..8 { for col in 0..8 { if (row+col)%2==1 {board[row*8+col]=1;} } }
        assert_eq!(legal_moves(&board,1,1).len(),7);
    }
    #[test]
    fn mandatory_capture_suppresses_quiet_moves() {
        let mut board=[0_i8;64];
        board[5*8+0]=1;
        board[4*8+1]=-1;
        board[2*8+3]=-1;
        let moves=legal_moves(&board,1,1|2|4|8);
        assert!(!moves.is_empty());
        assert!(moves.iter().all(|m| !m.2.is_empty()));
    }
    #[test]
    fn board_decoder_rejects_unknown_piece() {
        assert!(decode_board(&"x".repeat(64)).is_none());
    }
}


fn apply_move(board: &[i8;64], mv: &(usize,Vec<usize>,Vec<usize>), flags: i32) -> [i8;64] {
    let mut next=*board;
    let (from,path,victims)=mv;
    let turkish=flags&4!=0;
    let promotion_continues=flags&8!=0;
    let mut piece=next[*from];
    next[*from]=0;
    for (i,to) in path.iter().enumerate() {
        if !turkish && i<victims.len() {next[victims[i]]=0;}
        let row=*to/8;
        if piece.abs()==1 && promotion_continues && ((piece>0&&row==0)||(piece<0&&row==7)) {
            piece*=2;
        }
        next[*to]=piece;
        if i+1<path.len() {next[*to]=0;}
    }
    if turkish {for victim in victims {next[*victim]=0;}}
    if let Some(last)=path.last() {
        let row=*last/8;
        if piece.abs()==1 && ((piece>0&&row==0)||(piece<0&&row==7)) {next[*last]=piece*2;}
    }
    next
}

fn search_score(board: &[i8;64], turn: i8, depth: i32, mut alpha: i32,
                mut beta: i32, root: i8, flags: i32) -> i32 {
    const MATE:i32=100_000;
    let mut moves=legal_moves(board,turn,flags);
    if moves.is_empty() {return if turn==root {-MATE+depth} else {MATE-depth};}
    if depth<=0 {return evaluate(&board.iter().map(|p|match *p {1=> 'w',-1=>'b',2=>'W',-2=>'B',_=>'.'}).collect::<String>(),root as i32);}
    moves.sort_by_key(|m| -(m.2.len() as i32));
    if turn==root {
        let mut value=-MATE;
        for mv in moves {
            let child=apply_move(board,&mv,flags);
            value=value.max(search_score(&child,-turn,depth-1,alpha,beta,root,flags));
            alpha=alpha.max(value);
            if beta<=alpha {break;}
        }
        value
    } else {
        let mut value=MATE;
        for mv in moves {
            let child=apply_move(board,&mv,flags);
            value=value.min(search_score(&child,-turn,depth-1,alpha,beta,root,flags));
            beta=beta.min(value);
            if beta<=alpha {break;}
        }
        value
    }
}

fn best_move(board: &str, turn: i32, flags: i32, depth: i32) -> Option<(usize,Vec<usize>,Vec<usize>)> {
    if turn!=1 && turn != -1 {return None;}
    let decoded=decode_board(board)?;
    let moves=legal_moves(&decoded,turn as i8,flags);
    let mut best=None;
    let mut best_score=i32::MIN;
    for mv in moves {
        let child=apply_move(&decoded,&mv,flags);
        let score=search_score(&child,-(turn as i8),depth.saturating_sub(1),-100_000,100_000,turn as i8,flags);
        if score>best_score {best_score=score;best=Some(mv);}
    }
    best
}

#[no_mangle]
pub extern "system" fn Java_com_checkersgame_RustCheckers_nativeBestMove(
    mut env: JNIEnv, _class: JClass, board: JString, turn: jint, flags: jint, depth: jint,
) -> jni::sys::jstring {
    let text: String = match env.get_string(&board) {Ok(value)=>value.into(),Err(_)=>return std::ptr::null_mut()};
    let encoded=best_move(&text,turn,flags,depth).map(|(from,path,victims)| {
        let p=path.iter().map(|v|v.to_string()).collect::<Vec<_>>().join(",");
        let v=victims.iter().map(|v|v.to_string()).collect::<Vec<_>>().join(",");
        format!("{}|{}|{}",from,p,v)
    }).unwrap_or_default();
    match env.new_string(encoded) {Ok(value)=>value.into_raw(),Err(_)=>std::ptr::null_mut()}
}


#[cfg(test)]
mod search_tests {
    use super::{best_move,decode_board,apply_move,legal_moves};
    #[test]
    fn alpha_beta_returns_a_legal_move() {
        let mut cells=['.';64];
        cells[5*8]='w'; cells[2*8+1]='b';
        let encoded: String=cells.iter().collect();
        let chosen=best_move(&encoded,1,1|2|4|8,2).expect("a legal move");
        let board=decode_board(&encoded).unwrap();
        let legal=legal_moves(&board,1,1|2|4|8);
        assert!(legal.iter().any(|m|m.0==chosen.0 && m.1==chosen.1 && m.2==chosen.2));
        let after=apply_move(&board,&chosen,1|2|4|8);
        assert_ne!(after,board);
    }
}


fn parse_indices(value: &str) -> Option<Vec<usize>> {
    if value.is_empty() { return Some(Vec::new()); }
    value.split(',').map(|part| part.parse::<usize>().ok().filter(|v| *v < 64)).collect()
}

#[no_mangle]
pub extern "system" fn Java_com_checkersgame_RustCheckers_nativeApplyMove(
    mut env: JNIEnv, _class: JClass, board: JString, from: jint,
    path: JString, victims: JString, flags: jint,
) -> jni::sys::jstring {
    let board_text: String = match env.get_string(&board) { Ok(v) => v.into(), Err(_) => return std::ptr::null_mut() };
    let path_text: String = match env.get_string(&path) { Ok(v) => v.into(), Err(_) => return std::ptr::null_mut() };
    let victims_text: String = match env.get_string(&victims) { Ok(v) => v.into(), Err(_) => return std::ptr::null_mut() };
    let Some(decoded) = decode_board(&board_text) else { return std::ptr::null_mut(); };
    if from < 0 || from >= 64 { return std::ptr::null_mut(); }
    let Some(path_indices) = parse_indices(&path_text) else { return std::ptr::null_mut(); };
    let Some(victim_indices) = parse_indices(&victims_text) else { return std::ptr::null_mut(); };
    if path_indices.is_empty() || (!victim_indices.is_empty() && path_indices.len() != victim_indices.len()) {
        return std::ptr::null_mut();
    }
    let turn = decoded[from as usize].signum();
    if turn == 0 { return std::ptr::null_mut(); }
    let mv = (from as usize, path_indices, victim_indices);
    if !legal_moves(&decoded, turn, flags).iter()
        .any(|candidate| candidate.0 == mv.0 && candidate.1 == mv.1 && candidate.2 == mv.2) {
        return std::ptr::null_mut();
    }
    let result = apply_move(&decoded, &mv, flags).iter().map(|p| match *p {
        1 => 'w', -1 => 'b', 2 => 'W', -2 => 'B', _ => '.'
    }).collect::<String>();
    match env.new_string(result) { Ok(v) => v.into_raw(), Err(_) => std::ptr::null_mut() }
}


fn validate_saved_state(encoded: &str, turn: i32) -> bool {
    (turn == 1 || turn == -1) && decode_board(encoded).is_some()
}

fn validate_history(stored: &str) -> String {
    if stored.is_empty() { return String::new(); }

    // Recover from oversized or partially damaged preferences instead of
    // discarding the entire history. Only the newest 101 entries can survive.
    let mut newest_first = Vec::new();
    let mut output_bytes = 0usize;
    for entry in stored.rsplit(';').take(101) {
        // A valid entry is a 64-byte board, turn, separators and <=256 Unicode
        // label characters. Reject pathological fragments before allocating.
        if entry.len() > 1_200 { continue; }
        let mut fields = entry.splitn(3, ':');
        let board = fields.next().unwrap_or("");
        let turn_text = fields.next().unwrap_or("");
        let label = fields.next().unwrap_or("");
        let turn = match turn_text.parse::<i32>() {
            Ok(v) if v == 1 || v == -1 => v,
            _ => continue,
        };
        if !validate_saved_state(board, turn) { continue; }

        let safe_label: String = label.chars()
            .filter(|ch| !ch.is_control() && *ch != ';' && *ch != ':')
            .take(256)
            .collect();
        let normalized = format!("{}:{}:{}", board, turn, safe_label);
        let additional_bytes = normalized.len() + usize::from(!newest_first.is_empty());
        if output_bytes.saturating_add(additional_bytes) > 40_000 { break; }
        output_bytes += additional_bytes;
        newest_first.push(normalized);
    }
    newest_first.reverse();
    newest_first.join(";")
}

#[no_mangle]
pub extern "system" fn Java_com_checkersgame_RustCheckers_nativeValidateSavedState(
    mut env: JNIEnv, _class: JClass, board: JString, turn: jint,
) -> jni::sys::jboolean {
    let text: String = match env.get_string(&board) { Ok(value) => value.into(), Err(_) => return 0 };
    if validate_saved_state(&text, turn) { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_checkersgame_RustCheckers_nativeValidateHistory(
    mut env: JNIEnv, _class: JClass, history: JString,
) -> jni::sys::jstring {
    let text: String = match env.get_string(&history) { Ok(value) => value.into(), Err(_) => return std::ptr::null_mut() };
    match env.new_string(validate_history(&text)) {
        Ok(value) => value.into_raw(), Err(_) => std::ptr::null_mut()
    }
}

#[cfg(test)]
mod persistence_tests {
    use super::{validate_saved_state, validate_history};

    #[test]
    fn validates_saved_board_and_turn() {
        let board = ".".repeat(64);
        assert!(validate_saved_state(&board, 1));
        assert!(validate_saved_state(&board, -1));
        assert!(!validate_saved_state(&board, 0));
        assert!(!validate_saved_state("invalid", 1));
    }

    #[test]
    fn history_discards_corrupt_entries_and_keeps_latest_limit() {
        let board = ".".repeat(64);
        let stored = format!("bad;{}:1:start;{}:0:bad", board, board);
        assert_eq!(validate_history(&stored), format!("{}:1:start", board));
    }

    #[test]
    fn history_is_bounded_to_101_entries() {
        let board = ".".repeat(64);
        let entry = format!("{}:1:move", board);
        let stored = std::iter::repeat(entry).take(105).collect::<Vec<_>>().join(";");
        assert_eq!(validate_history(&stored).split(';').count(), 101);
    }

    #[test]
    fn oversized_corrupt_history_salvages_valid_recent_entries() {
        let board = ".".repeat(64);
        let stored = format!("{};{}:1:recovered", "x".repeat(40_001), board);
        assert_eq!(validate_history(&stored), format!("{}:1:recovered", board));
    }

    #[test]
    fn oversized_history_keeps_newest_valid_entries_within_byte_limit() {
        let board = ".".repeat(64);
        let long_label = "я".repeat(256);
        let entry = format!("{}:1:{}", board, long_label);
        let stored = std::iter::repeat(entry).take(101).collect::<Vec<_>>().join(";");
        let recovered = validate_history(&stored);
        assert!(recovered.len() <= 40_000);
        assert!(recovered.ends_with(&format!("{}:1:{}", board, long_label)));
        assert!(recovered.split(';').count() < 101);
    }
}


fn append_history(stored: &str, board: &str, turn: i32, label: &str) -> String {
    if !validate_saved_state(board, turn) { return validate_history(stored); }
    let mut history = validate_history(stored);
    let safe_label: String = label.chars()
        .filter(|ch| !ch.is_control() && *ch != ';' && *ch != ':')
        .take(256)
        .collect();
    if !history.is_empty() { history.push(';'); }
    history.push_str(&format!("{}:{}:{}", board, turn, safe_label));
    // Keep the newest entries when UTF-8 labels make the byte limit exceed 40 KB.
    while history.len() > 40_000 {
        match history.find(';') {
            Some(separator) => { history.drain(..=separator); }
            None => return String::new(),
        }
    }
    validate_history(&history)
}

fn truncate_history(stored: &str, keep: usize) -> String {
    if keep == 0 { return String::new(); }
    let valid = validate_history(stored);
    let mut entries: Vec<&str> = valid.split(';').filter(|entry| !entry.is_empty()).collect();
    if entries.len() > keep { entries.drain(0..entries.len()-keep); }
    entries.join(";")
}

fn repetition_count(stored: &str, board: &str, turn: i32) -> i32 {
    if !validate_saved_state(board, turn) { return 0; }
    validate_history(stored).split(';').filter(|entry| {
        let mut fields = entry.splitn(3, ':');
        fields.next() == Some(board) && fields.next() == Some(if turn == 1 { "1" } else { "-1" })
    }).count() as i32
}

#[no_mangle]
pub extern "system" fn Java_com_checkersgame_RustCheckers_nativeAppendHistory(
    mut env: JNIEnv, _class: JClass, stored: JString, board: JString, turn: jint, label: JString,
) -> jni::sys::jstring {
    let stored_text: String = match env.get_string(&stored) { Ok(v) => v.into(), Err(_) => return std::ptr::null_mut() };
    let board_text: String = match env.get_string(&board) { Ok(v) => v.into(), Err(_) => return std::ptr::null_mut() };
    let label_text: String = match env.get_string(&label) { Ok(v) => v.into(), Err(_) => return std::ptr::null_mut() };
    match env.new_string(append_history(&stored_text, &board_text, turn, &label_text)) {
        Ok(v) => v.into_raw(), Err(_) => std::ptr::null_mut()
    }
}

#[no_mangle]
pub extern "system" fn Java_com_checkersgame_RustCheckers_nativeTruncateHistory(
    mut env: JNIEnv, _class: JClass, stored: JString, keep: jint,
) -> jni::sys::jstring {
    let stored_text: String = match env.get_string(&stored) { Ok(v) => v.into(), Err(_) => return std::ptr::null_mut() };
    match env.new_string(truncate_history(&stored_text, keep.max(0) as usize)) {
        Ok(v) => v.into_raw(), Err(_) => std::ptr::null_mut()
    }
}

#[no_mangle]
pub extern "system" fn Java_com_checkersgame_RustCheckers_nativeRepetitionCount(
    mut env: JNIEnv, _class: JClass, stored: JString, board: JString, turn: jint,
) -> jint {
    let stored_text: String = match env.get_string(&stored) { Ok(v) => v.into(), Err(_) => return 0 };
    let board_text: String = match env.get_string(&board) { Ok(v) => v.into(), Err(_) => return 0 };
    repetition_count(&stored_text, &board_text, turn)
}

#[cfg(test)]
mod history_operation_tests {
    use super::{append_history, truncate_history, repetition_count};

    #[test]
    fn append_keeps_latest_101_entries() {
        let board = ".".repeat(64);
        let mut history = String::new();
        for i in 0..105 {
            history = append_history(&history, &board, 1, &format!("move{}", i));
        }
        assert_eq!(history.split(';').count(), 101);
        assert!(history.contains("move104"));
        assert!(!history.contains("move3:"));
    }

    #[test]
    fn truncate_keeps_requested_tail() {
        let board = ".".repeat(64);
        let one = append_history("", &board, 1, "start");
        let two = append_history(&one, &board, -1, "reply");
        assert_eq!(truncate_history(&two, 1), format!("{}:-1:reply", board));
    }

    #[test]
    fn repetition_count_matches_board_and_turn() {
        let board = ".".repeat(64);
        let history = append_history("", &board, 1, "start");
        let history = append_history(&history, &board, -1, "other side");
        assert_eq!(repetition_count(&history, &board, 1), 1);
        assert_eq!(repetition_count(&history, &board, -1), 1);
    }
}


const SAVE_MAGIC: &str = "CKS2";

fn saved_state_checksum(board: &str, turn: i32) -> u64 {
    // FNV-1a is a compact corruption detector, not an authentication mechanism.
    let mut hash = 0xcbf29ce484222325_u64;
    for byte in format!("{}:{}", turn, board).bytes() {
        hash ^= byte as u64;
        hash = hash.wrapping_mul(0x100000001b3);
    }
    hash
}

fn encode_saved_state(board: &str, turn: i32) -> Option<String> {
    if !validate_saved_state(board, turn) { return None; }
    Some(format!("{}:{}:{}:{:016x}", SAVE_MAGIC, turn, board, saved_state_checksum(board, turn)))
}

fn decode_saved_state(encoded: &str) -> Option<(String, i32)> {
    if let Some(legacy) = encoded.strip_prefix("CKS1:") {
        let (turn_text, board) = legacy.split_once(':')?;
        if board.len() != BOARD_CELLS { return None; }
        let turn = turn_text.parse::<i32>().ok()?;
        if !validate_saved_state(board, turn) { return None; }
        return Some((board.to_string(), turn));
    }

    let mut fields = encoded.splitn(4, ':');
    if fields.next()? != SAVE_MAGIC { return None; }
    let turn = fields.next()?.parse::<i32>().ok()?;
    let board = fields.next()?;
    let checksum_text = fields.next()?;
    if board.len() != BOARD_CELLS || checksum_text.len() != 16 { return None; }
    if !validate_saved_state(board, turn) { return None; }
    let checksum = u64::from_str_radix(checksum_text, 16).ok()?;
    if checksum != saved_state_checksum(board, turn) { return None; }
    Some((board.to_string(), turn))
}

#[no_mangle]
pub extern "system" fn Java_com_checkersgame_RustCheckers_nativeEncodeSavedState(
    mut env: JNIEnv, _class: JClass, board: JString, turn: jint,
) -> jni::sys::jstring {
    let board_text: String = match env.get_string(&board) { Ok(v) => v.into(), Err(_) => return std::ptr::null_mut() };
    match encode_saved_state(&board_text, turn) {
        Some(value) => match env.new_string(value) { Ok(v) => v.into_raw(), Err(_) => std::ptr::null_mut() },
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_checkersgame_RustCheckers_nativeDecodeSavedState(
    mut env: JNIEnv, _class: JClass, encoded: JString,
) -> jni::sys::jstring {
    let text: String = match env.get_string(&encoded) { Ok(v) => v.into(), Err(_) => return std::ptr::null_mut() };
    match decode_saved_state(&text) {
        Some((board, turn)) => match env.new_string(format!("{}:{}", board, turn)) {
            Ok(v) => v.into_raw(), Err(_) => std::ptr::null_mut()
        },
        None => std::ptr::null_mut(),
    }
}

#[cfg(test)]
mod versioned_save_tests {
    use super::{encode_saved_state, decode_saved_state};

    #[test]
    fn versioned_save_round_trips_board_and_turn_with_checksum() {
        let board = ".".repeat(64);
        let encoded = encode_saved_state(&board, -1).unwrap();
        assert!(encoded.starts_with(&format!("CKS2:-1:{}:", board)));
        assert_eq!(decode_saved_state(&encoded), Some((board, -1)));
    }

    #[test]
    fn legacy_cks1_save_remains_readable() {
        let board = ".".repeat(64);
        assert_eq!(decode_saved_state(&format!("CKS1:1:{}", board)), Some((board, 1)));
    }

    #[test]
    fn versioned_save_rejects_unknown_versions_and_corruption() {
        let board = ".".repeat(64);
        assert!(decode_saved_state(&format!("CKS3:1:{}:0000000000000000", board)).is_none());
        assert!(decode_saved_state(&format!("CKS1:0:{}", board)).is_none());
        assert!(decode_saved_state(&format!("CKS1:1:{}", "x".repeat(64))).is_none());
        let encoded = encode_saved_state(&board, 1).unwrap();
        let corrupted = encoded.replacen(&board, &format!("{}x", &board[..63]), 1);
        assert!(decode_saved_state(&corrupted).is_none());
    }
}


fn history_count(stored: &str) -> usize {
    validate_history(stored).split(';').filter(|entry| !entry.is_empty()).count()
}

fn history_entry(stored: &str, index: usize) -> Option<String> {
    let valid = validate_history(stored);
    let entry = valid.split(';').filter(|entry| !entry.is_empty()).nth(index)?;
    Some(entry.to_string())
}

#[no_mangle]
pub extern "system" fn Java_com_checkersgame_RustCheckers_nativeHistoryCount(
    mut env: JNIEnv, _class: JClass, stored: JString,
) -> jint {
    let text: String = match env.get_string(&stored) { Ok(v) => v.into(), Err(_) => return 0 };
    history_count(&text).min(i32::MAX as usize) as jint
}

#[no_mangle]
pub extern "system" fn Java_com_checkersgame_RustCheckers_nativeHistoryEntry(
    mut env: JNIEnv, _class: JClass, stored: JString, index: jint,
) -> jni::sys::jstring {
    if index < 0 { return std::ptr::null_mut(); }
    let text: String = match env.get_string(&stored) { Ok(v) => v.into(), Err(_) => return std::ptr::null_mut() };
    match history_entry(&text, index as usize) {
        Some(entry) => match env.new_string(entry) { Ok(v) => v.into_raw(), Err(_) => std::ptr::null_mut() },
        None => std::ptr::null_mut(),
    }
}

#[cfg(test)]
mod history_read_tests {
    use super::{append_history, history_count, history_entry};

    #[test]
    fn reads_history_entries_by_index_in_order() {
        let board = ".".repeat(64);
        let first = append_history("", &board, 1, "start");
        let stored = append_history(&first, &board, -1, "reply:with:colon");
        assert_eq!(history_count(&stored), 2);
        assert_eq!(history_entry(&stored, 0).unwrap(), format!("{}:1:start", board));
        assert_eq!(history_entry(&stored, 1).unwrap(), format!("{}:-1:replywithcolon", board));
        assert!(history_entry(&stored, 2).is_none());
    }
}

#[cfg(test)]
mod save_boundary_tests {
    use super::{encode_saved_state, decode_saved_state};

    #[test]
    fn rejects_malformed_save_records() {
        let board = ".".repeat(64);
        for record in [
            String::new(),
            format!("CKS1:1:{}", ".".repeat(63)),
            format!("CKS1:1:{}", ".".repeat(65)),
            format!("CKS1:2:{board}"),
            format!("CKS1:not-a-turn:{board}"),
            format!("CKS1:1:{board}:extra"),
        ] {
            assert!(decode_saved_state(&record).is_none(), "{record}");
        }
    }

    #[test]
    fn round_trips_both_turns() {
        let board = ".".repeat(64);
        for turn in [-1, 1] {
            let encoded = encode_saved_state(&board, turn).unwrap();
            assert_eq!(decode_saved_state(&encoded), Some((board.clone(), turn)));
        }
    }
}

#[cfg(test)]
mod history_utf8_limit_tests {
    use super::{append_history, validate_history};

    #[test]
    fn long_unicode_labels_keep_latest_history() {
        let board = ".".repeat(64);
        let label = "界".repeat(256);
        let mut history = String::new();
        for _ in 0..100 {
            history = append_history(&history, &board, 1, &label);
            assert!(!history.is_empty());
            assert!(history.len() <= 40_000);
            assert_eq!(validate_history(&history), history);
        }
        assert!(history.ends_with(&label));
    }
}


use std::sync::atomic::{AtomicU64, Ordering};
use std::time::{SystemTime, UNIX_EPOCH};

static MOVE_PICK_COUNTER: AtomicU64 = AtomicU64::new(0);

fn random_index(length: usize) -> usize {
    if length <= 1 { return 0; }
    let clock = SystemTime::now().duration_since(UNIX_EPOCH)
        .map(|duration| duration.as_nanos() as u64).unwrap_or(0);
    let mut value = clock ^ MOVE_PICK_COUNTER.fetch_add(0x9E37_79B9_7F4A_7C15, Ordering::Relaxed);
    value ^= value << 13;
    value ^= value >> 7;
    value ^= value << 17;
    (value as usize) % length
}

fn difficulty_settings(difficulty: i32) -> (i32, i32) {
    let level = difficulty.clamp(1, 9);
    let depth = match level {
        1 => 0,
        2 => 1,
        3 | 4 => 2,
        5 | 6 => 3,
        7 | 8 => 4,
        _ => 5,
    };
    (depth, (9 - level) * 22)
}

fn choose_move(
    board_text: &str,
    turn: i32,
    flags: i32,
    difficulty: i32,
) -> Option<(usize, Vec<usize>, Vec<usize>)> {
    if turn != 1 && turn != -1 { return None; }
    let board = decode_board(board_text)?;
    let moves = legal_moves(&board, turn as i8, flags);
    if moves.is_empty() { return None; }

    let level = difficulty.clamp(1, 9);
    if level == 1 {
        let selected = random_index(moves.len());
        return moves.into_iter().nth(selected);
    }

    let (depth, tolerance) = difficulty_settings(level);
    let mut scored = Vec::with_capacity(moves.len());
    let mut best_score = i32::MIN;
    let mut table = HashMap::with_capacity(16_384);
    for mv in moves {
        let child = apply_move(&board, &mv, flags);
        let score = search_score_cached(
            &child,
            -(turn as i8),
            depth.saturating_sub(1),
            -100_000,
            100_000,
            turn as i8,
            flags,
            &mut table,
        );
        best_score = best_score.max(score);
        scored.push((mv, score));
    }

    let threshold = best_score.saturating_sub(tolerance);
    let candidates: Vec<_> = scored.into_iter()
        .filter(|(_, score)| *score >= threshold)
        .map(|(mv, _)| mv)
        .collect();
    let selected = random_index(candidates.len());
    candidates.into_iter().nth(selected)
}

#[no_mangle]
pub extern "system" fn Java_com_checkersgame_RustCheckers_nativeChooseMove(
    mut env: JNIEnv,
    _class: JClass,
    board: JString,
    turn: jint,
    flags: jint,
    difficulty: jint,
) -> jni::sys::jstring {
    let text: String = match env.get_string(&board) {
        Ok(value) => value.into(),
        Err(_) => return std::ptr::null_mut(),
    };
    let encoded = choose_move(&text, turn, flags, difficulty)
        .map(|(from, path, victims)| {
            let path = path.iter().map(|value| value.to_string()).collect::<Vec<_>>().join(",");
            let victims = victims.iter().map(|value| value.to_string()).collect::<Vec<_>>().join(",");
            format!("{}|{}|{}", from, path, victims)
        })
        .unwrap_or_default();
    match env.new_string(encoded) {
        Ok(value) => value.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[cfg(test)]
mod difficulty_ai_tests {
    use super::{choose_move, decode_board, difficulty_settings, legal_moves};

    #[test]
    fn all_difficulty_levels_keep_their_configured_depth_and_tolerance() {
        assert_eq!(difficulty_settings(1), (0, 176));
        assert_eq!(difficulty_settings(2), (1, 154));
        assert_eq!(difficulty_settings(3), (2, 132));
        assert_eq!(difficulty_settings(5), (3, 88));
        assert_eq!(difficulty_settings(7), (4, 44));
        assert_eq!(difficulty_settings(9), (5, 0));
        assert_eq!(difficulty_settings(99), difficulty_settings(9));
        assert_eq!(difficulty_settings(-1), difficulty_settings(1));
    }

    #[test]
    fn chooser_returns_only_legal_moves_at_low_and_high_difficulty() {
        let mut cells = ['.'; 64];
        cells[5 * 8] = 'w';
        cells[2 * 8 + 1] = 'b';
        let encoded: String = cells.iter().collect();
        let board = decode_board(&encoded).unwrap();
        let legal = legal_moves(&board, 1, 1 | 2 | 4 | 8);

        for level in [1, 2, 5, 9] {
            let chosen = choose_move(&encoded, 1, 1 | 2 | 4 | 8, level)
                .expect("position has a legal move");
            assert!(legal.iter().any(|candidate| {
                candidate.0 == chosen.0 && candidate.1 == chosen.1 && candidate.2 == chosen.2
            }));
        }
    }

    #[test]
    fn chooser_rejects_invalid_turn_and_terminal_position() {
        let board = ".".repeat(64);
        assert!(choose_move(&board, 0, 0, 5).is_none());
        assert!(choose_move(&board, 1, 0, 5).is_none());
    }
}


use std::collections::HashMap;

#[derive(Clone, Copy, Hash, PartialEq, Eq)]
struct SearchKey {
    board: [i8; 64],
    turn: i8,
    root: i8,
    depth: i32,
    flags: i32,
}

#[derive(Clone, Copy)]
struct SearchEntry {
    score: i32,
    bound: u8,
}

const TT_EXACT: u8 = 0;
const TT_LOWER: u8 = 1;
const TT_UPPER: u8 = 2;
const MAX_SEARCH_ENTRIES: usize = 50_000;

fn search_score_cached(
    board: &[i8; 64],
    turn: i8,
    depth: i32,
    mut alpha: i32,
    mut beta: i32,
    root: i8,
    flags: i32,
    table: &mut HashMap<SearchKey, SearchEntry>,
) -> i32 {
    let key = SearchKey { board: *board, turn, root, depth, flags };
    let original_alpha = alpha;
    let original_beta = beta;

    if let Some(entry) = table.get(&key).copied() {
        match entry.bound {
            TT_EXACT => return entry.score,
            TT_LOWER => alpha = alpha.max(entry.score),
            TT_UPPER => beta = beta.min(entry.score),
            _ => {}
        }
        if alpha >= beta { return entry.score; }
    }

    const MATE: i32 = 100_000;
    let mut moves = legal_moves(board, turn, flags);
    let value = if moves.is_empty() {
        if turn == root { -MATE + depth } else { MATE - depth }
    } else if depth <= 0 {
        let encoded = board.iter().map(|piece| match *piece {
            1 => 'w', -1 => 'b', 2 => 'W', -2 => 'B', _ => '.'
        }).collect::<String>();
        evaluate(&encoded, root as i32)
    } else {
        moves.sort_by_key(|mv| -(mv.2.len() as i32));
        if turn == root {
            let mut best = -MATE;
            for mv in moves {
                let child = apply_move(board, &mv, flags);
                best = best.max(search_score_cached(
                    &child, -turn, depth - 1, alpha, beta, root, flags, table
                ));
                alpha = alpha.max(best);
                if beta <= alpha { break; }
            }
            best
        } else {
            let mut best = MATE;
            for mv in moves {
                let child = apply_move(board, &mv, flags);
                best = best.min(search_score_cached(
                    &child, -turn, depth - 1, alpha, beta, root, flags, table
                ));
                beta = beta.min(best);
                if beta <= alpha { break; }
            }
            best
        }
    };

    let bound = if value <= original_alpha {
        TT_UPPER
    } else if value >= original_beta {
        TT_LOWER
    } else {
        TT_EXACT
    };
    if table.len() < MAX_SEARCH_ENTRIES || table.contains_key(&key) {
        table.insert(key, SearchEntry { score: value, bound });
    }
    value
}

#[cfg(test)]
mod transposition_table_tests {
    use super::{decode_board, search_score, search_score_cached, SearchKey, SearchEntry};
    use std::collections::HashMap;

    #[test]
    fn cached_search_matches_reference_search() {
        let mut cells = ['.'; 64];
        cells[5 * 8] = 'w';
        cells[2 * 8 + 1] = 'b';
        cells[1 * 8 + 6] = 'B';
        let encoded: String = cells.iter().collect();
        let board = decode_board(&encoded).unwrap();
        let flags = 1 | 2 | 4 | 8;
        let reference = search_score(&board, 1, 3, -100_000, 100_000, 1, flags);
        let mut table: HashMap<SearchKey, SearchEntry> = HashMap::new();
        let cached = search_score_cached(&board, 1, 3, -100_000, 100_000, 1, flags, &mut table);
        assert_eq!(cached, reference);
        assert!(!table.is_empty());
    }

    #[test]
    fn exact_cached_result_is_reused() {
        let mut cells = ['.'; 64];
        cells[5 * 8] = 'w';
        cells[2 * 8 + 1] = 'b';
        let encoded: String = cells.iter().collect();
        let board = decode_board(&encoded).unwrap();
        let mut table: HashMap<SearchKey, SearchEntry> = HashMap::new();
        let first = search_score_cached(&board, 1, 2, -100_000, 100_000, 1, 1 | 2 | 4 | 8, &mut table);
        let cached_entries = table.len();
        let second = search_score_cached(&board, 1, 2, -100_000, 100_000, 1, 1 | 2 | 4 | 8, &mut table);
        assert_eq!(first, second);
        assert_eq!(table.len(), cached_entries);
    }
}
